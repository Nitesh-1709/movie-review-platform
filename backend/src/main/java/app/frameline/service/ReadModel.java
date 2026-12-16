package app.frameline.service;

import app.frameline.dto.Dto.*;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

/** Shared read queries (films and diary entries joined with ratings and viewer state). */
@Component
public class ReadModel {
    public final JdbcTemplate jdbc;

    public ReadModel(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ----- films -----
    public static final String FILM_COLS = """
            f.id, f.title, f.release_year, f.genres, f.language, f.director, f.description,
            f.poster_path, f.backdrop_path, f.release_date, f.runtime, f.tagline, f.tmdb_rating, f.trailer_key, f.popularity,
            coalesce(r.a, 0) as avg_rating, coalesce(r.c, 0) as rating_count,
            coalesce(s.watched, false) as w, coalesce(s.liked, false) as l, coalesce(s.watchlist, false) as wl""";

    /** FROM clause; first bind parameter is the viewer id (-1 for anonymous). */
    public static final String FILM_FROM = """
            from films f
            left join (select film_id, avg(rating) a, count(*) c from current_ratings group by film_id) r on r.film_id = f.id
            left join film_status s on s.film_id = f.id and s.user_id = ?""";

    public static List<String> splitGenres(String g) {
        if (g == null || g.isBlank()) return List.of();
        return Arrays.stream(g.split(",")).map(String::trim).filter(x -> !x.isEmpty()).toList();
    }

    public static final RowMapper<FilmView> FILM = (rs, i) -> new FilmView(rs.getLong("id"), rs.getString("title"),
            (Integer) rs.getObject("release_year"), splitGenres(rs.getString("genres")), rs.getString("language"),
            rs.getString("director"), rs.getString("description"),
            Math.round(rs.getDouble("avg_rating") * 100.0) / 100.0, rs.getInt("rating_count"),
            rs.getBoolean("w"), rs.getBoolean("l"), rs.getBoolean("wl"),
            rs.getString("poster_path"), rs.getString("backdrop_path"),
            rs.getDate("release_date") == null ? null : rs.getDate("release_date").toLocalDate(),
            (Integer) rs.getObject("runtime"), rs.getString("tagline"),
            rs.getBigDecimal("tmdb_rating") == null ? null : rs.getBigDecimal("tmdb_rating").doubleValue(),
            rs.getString("trailer_key"));

    public FilmView film(long id, long viewer) {
        List<FilmView> l = jdbc.query("select " + FILM_COLS + " " + FILM_FROM + " where f.id = ?", FILM, viewer, id);
        if (l.isEmpty()) throw ApiException.notFound("Film");
        return l.get(0);
    }

    public List<FilmView> filmsByIds(List<Long> ids, long viewer) {
        if (ids.isEmpty()) return List.of();
        String in = ids.stream().map(x -> "?").collect(Collectors.joining(","));
        List<Object> args = new ArrayList<>();
        args.add(viewer);
        args.addAll(ids);
        Map<Long, FilmView> byId = jdbc.query("select " + FILM_COLS + " " + FILM_FROM + " where f.id in (" + in + ")", FILM, args.toArray())
                .stream().collect(Collectors.toMap(FilmView::id, f -> f));
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    // ----- diary entries -----
    private static final String ENTRY_SELECT = """
            select e.id, e.user_id, u.username, u.display_name, e.film_id, f.title, f.release_year, e.rating, e.review,
                   e.watched_on, e.rewatch, e.spoiler, e.spoiler_auto, e.created_at,
                   (select count(*) from entry_likes l where l.entry_id = e.id) as likes,
                   (select count(*) from comments c where c.entry_id = e.id) as comments,
                   (select count(*) from entry_likes l where l.entry_id = e.id and l.user_id = ?) as liked_me,
                   (select count(*) from film_status s where s.film_id = e.film_id and s.user_id = ? and s.watched = true) as viewer_w
            from diary_entries e join users u on u.id = e.user_id join films f on f.id = e.film_id """;

    private static RowMapper<EntryView> entryMapper() {
        return (ResultSet rs, int i) -> mapEntry(rs);
    }

    private static EntryView mapEntry(ResultSet rs) throws SQLException {
        java.math.BigDecimal rating = rs.getBigDecimal("rating");
        return new EntryView(rs.getLong("id"), rs.getLong("user_id"), rs.getString("username"), rs.getString("display_name"),
                rs.getLong("film_id"), rs.getString("title"), (Integer) rs.getObject("release_year"),
                rating == null ? null : rating.doubleValue(), rs.getString("review"),
                rs.getDate("watched_on").toLocalDate(), rs.getBoolean("rewatch"),
                rs.getBoolean("spoiler") || rs.getBoolean("spoiler_auto"), rs.getInt("likes"), rs.getInt("comments"),
                rs.getInt("liked_me") > 0, rs.getInt("viewer_w") > 0, rs.getTimestamp("created_at").toLocalDateTime());
    }

    /** Runs an entry query; {@code tail} is the WHERE/ORDER/LIMIT part and {@code args} its bind values. */
    public List<EntryView> entries(long viewer, String tail, Object... args) {
        Object[] all = new Object[args.length + 2];
        all[0] = viewer;
        all[1] = viewer;
        System.arraycopy(args, 0, all, 2, args.length);
        return jdbc.query(ENTRY_SELECT + " " + tail, entryMapper(), all);
    }

    public EntryView entry(long id, long viewer) {
        List<EntryView> l = entries(viewer, "where e.id = ?", id);
        if (l.isEmpty()) throw ApiException.notFound("Entry");
        return l.get(0);
    }

    public UserBrief brief(long userId) {
        List<UserBrief> l = jdbc.query("select id, username, display_name from users where id = ?",
                (rs, i) -> new UserBrief(rs.getLong(1), rs.getString(2), rs.getString(3)), userId);
        if (l.isEmpty()) throw ApiException.notFound("User");
        return l.get(0);
    }

    public long userIdByUsername(String username) {
        List<Long> l = jdbc.queryForList("select id from users where lower(username) = lower(?)", Long.class, username);
        if (l.isEmpty()) throw ApiException.notFound("User");
        return l.get(0);
    }

    public static List<Integer> histogram(List<Double> ratings) {
        Integer[] b = new Integer[10];
        Arrays.fill(b, 0);
        for (Double r : ratings) {
            int idx = (int) Math.round(r * 2) - 1;
            if (idx >= 0 && idx < 10) b[idx]++;
        }
        return Arrays.asList(b);
    }
}
