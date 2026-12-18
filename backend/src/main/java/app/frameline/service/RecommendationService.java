package app.frameline.service;

import app.frameline.dto.Dto.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * "Picked for you": scores unseen films from taste setup, loved films and followed users' ratings. Only films that are
 * airing now (released in the last 75 days) are recommended, so every pick is something you can watch in theatres today.
 */
@Service
public class RecommendationService {
    private final ReadModel rm;

    public RecommendationService(ReadModel rm) {
        this.rm = rm;
    }

    private record Row(long id, String genres, String language, String director) {}

    public List<Recommendation> forUser(long userId, int limit) {
        var jdbc = rm.jdbc;
        java.time.LocalDate today = java.time.LocalDate.now();
        java.sql.Date from = java.sql.Date.valueOf(today.minusDays(75)), to = java.sql.Date.valueOf(today);
        // Only films airing now are ever recommended, so only those rows are loaded.
        List<Row> all = jdbc.query("select id, genres, language, director from films where release_date <= ? and release_date >= ?",
                (rs, i) -> new Row(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4)), to, from);
        Set<Long> airing = all.stream().map(Row::id).collect(Collectors.toSet());
        Set<Long> seen = new HashSet<>(jdbc.queryForList(
                "select film_id from film_status where user_id = ? and watched = true", Long.class, userId));
        seen.addAll(jdbc.queryForList("select film_id from diary_entries where user_id = ?", Long.class, userId));

        Set<String> tasteGenres = new HashSet<>(jdbc.queryForList("select val from user_taste where user_id = ? and kind = 'GENRE'", String.class, userId));
        Set<String> tasteLangs = new HashSet<>(jdbc.queryForList("select val from user_taste where user_id = ? and kind = 'LANGUAGE'", String.class, userId));

        // Films the user loved: rated >= 4 or liked.
        Set<Long> loved = new LinkedHashSet<>(jdbc.queryForList("select film_id from current_ratings where user_id = ? and rating >= 4", Long.class, userId));
        loved.addAll(jdbc.queryForList("select film_id from film_status where user_id = ? and liked = true", Long.class, userId));
        // Genres, director, language and title of the films the user loved (these need not be airing).
        Map<Long, Row> byId = new HashMap<>();
        Map<Long, String> titles = new HashMap<>();
        if (!loved.isEmpty()) {
            String in = loved.stream().map(x -> "?").collect(Collectors.joining(","));
            jdbc.query("select id, genres, language, director, title from films where id in (" + in + ")", rs -> {
                byId.put(rs.getLong(1), new Row(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4)));
                titles.put(rs.getLong(1), rs.getString(5));
            }, loved.toArray());
        }

        Map<String, Integer> lovedGenres = new HashMap<>();
        Map<String, Long> lovedDirectors = new HashMap<>();
        Map<String, Integer> lovedLangs = new HashMap<>();
        for (Long id : loved) {
            Row r = byId.get(id);
            if (r == null) continue;
            ReadModel.splitGenres(r.genres()).forEach(g -> lovedGenres.merge(g, 1, Integer::sum));
            if (r.director() != null) lovedDirectors.putIfAbsent(r.director(), id);
            if (r.language() != null) lovedLangs.merge(r.language(), 1, Integer::sum);
        }

        // Ratings of 4+ from people this user follows.
        Map<Long, List<String>> fromFriends = new HashMap<>();
        jdbc.query("""
                select cr.film_id, u.display_name, cr.rating from current_ratings cr
                join follows fo on fo.followee_id = cr.user_id and fo.follower_id = ?
                join users u on u.id = cr.user_id where cr.rating >= 4 order by cr.rating desc""", rs -> {
            fromFriends.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>())
                    .add(rs.getString(2) + " rated it " + rs.getBigDecimal(3).stripTrailingZeros().toPlainString() + "★");
        }, userId);

        Map<Long, double[]> community = new HashMap<>();
        jdbc.query("select film_id, avg(rating), count(*) from current_ratings group by film_id", rs -> {
            community.put(rs.getLong(1), new double[]{rs.getDouble(2), rs.getDouble(3)});
        });

        record Scored(long id, double score, List<String> reasons) {}
        List<Scored> scored = new ArrayList<>();
        for (Row r : all) {
            if (seen.contains(r.id()) || !airing.contains(r.id())) continue;
            double score = 0;
            List<String> reasons = new ArrayList<>();
            List<String> gs = ReadModel.splitGenres(r.genres());
            List<String> tg = gs.stream().filter(tasteGenres::contains).toList();
            if (!tg.isEmpty()) {
                score += 2.0 * tg.size();
                reasons.add("Matches your taste for " + String.join(" & ", tg));
            }
            List<String> lg = gs.stream().filter(lovedGenres::containsKey).filter(g -> !tg.contains(g)).toList();
            if (!lg.isEmpty()) {
                score += 1.0 * lg.size();
                reasons.add("You tend to love " + String.join(" & ", lg) + " films");
            }
            if (r.director() != null && lovedDirectors.containsKey(r.director())) {
                score += 3;
                reasons.add("From " + r.director() + ", director of " + titles.get(lovedDirectors.get(r.director())) + ", which you loved");
            }
            if (r.language() != null && (tasteLangs.contains(r.language()) || lovedLangs.containsKey(r.language()))) {
                score += 1.5;
                reasons.add("Another " + r.language() + " film for you");
            }
            List<String> friends = fromFriends.get(r.id());
            if (friends != null) {
                score += 2.5 * Math.min(friends.size(), 2);
                reasons.add(friends.get(0) + (friends.size() > 1 ? " (+" + (friends.size() - 1) + " more you follow)" : ""));
            }
            double[] c = community.get(r.id());
            if (c != null && c[0] >= 4 && c[1] >= 2) {
                score += 1;
                reasons.add("Highly rated by the community (" + String.format("%.1f", c[0]) + "★)");
            }
            if (c != null) score += c[0] / 10.0;
            if (score > 0.5 && !reasons.isEmpty()) scored.add(new Scored(r.id(), score, reasons));
        }
        scored.sort(Comparator.comparingDouble(Scored::score).reversed());
        List<Scored> top = scored.stream().limit(limit).toList();
        List<FilmView> views = rm.filmsByIds(top.stream().map(Scored::id).toList(), userId);
        List<Recommendation> out = new ArrayList<>();
        for (int i = 0; i < views.size(); i++) {
            Scored s = top.get(i);
            out.add(new Recommendation(views.get(i), Math.round(s.score() * 10) / 10.0, s.reasons().stream().limit(3).toList()));
        }
        if (out.size() < limit) {
            // Not enough personal signal: fill up with the most popular films airing right now.
            Set<Long> have = out.stream().map(r -> r.film().id()).collect(Collectors.toSet());
            for (FilmView f : rm.jdbc.query("select " + ReadModel.FILM_COLS + " " + ReadModel.FILM_FROM
                    + " where f.release_date <= ? and f.release_date >= ? order by coalesce(f.popularity, 0) desc, f.title limit " + (limit + seen.size() + have.size()),
                    ReadModel.FILM, userId, java.sql.Date.valueOf(today), java.sql.Date.valueOf(today.minusDays(75)))) {
                if (!seen.contains(f.id()) && !have.contains(f.id()) && out.size() < limit) {
                    out.add(new Recommendation(f, 0, List.of("Top airing now")));
                }
            }
        }
        return out;
    }
}
