package app.frameline.service;

import app.frameline.data.*;
import app.frameline.dto.Dto.*;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileService {
    private final ReadModel rm;
    private final UserRepository users;
    private final FavoriteRepository favorites;
    private final FilmRepository films;
    private final FollowRepository follows;

    public ProfileService(ReadModel rm, UserRepository users, FavoriteRepository favorites, FilmRepository films,
                          FollowRepository follows) {
        this.rm = rm;
        this.users = users;
        this.favorites = favorites;
        this.films = films;
        this.follows = follows;
    }

    public ProfileView profile(String username, long viewer) {
        User u = users.findByUsernameIgnoreCase(username).orElseThrow(() -> ApiException.notFound("User"));
        long id = u.getId();
        var j = rm.jdbc;
        int watched = count("select count(*) from film_status where user_id = ? and watched = true", id);
        int thisYear = count("select count(distinct film_id) from diary_entries where user_id = ? and year(watched_on) = ?", id, LocalDate.now().getYear());
        int reviews = count("select count(*) from diary_entries where user_id = ? and review is not null", id);
        int watchlist = count("select count(*) from film_status where user_id = ? and watchlist = true", id);
        int lists = count("select count(*) from film_lists where user_id = ?", id);
        List<Double> ratings = j.query("select rating from current_ratings where user_id = ?", (rs, i) -> rs.getBigDecimal(1).doubleValue(), id);
        Double avg = ratings.isEmpty() ? null : Math.round(ratings.stream().mapToDouble(d -> d).average().orElse(0) * 100) / 100.0;
        List<Long> favIds = j.queryForList("select film_id from favorites where user_id = ? order by sort_order", Long.class, id);
        List<String> topGenres = new ArrayList<>();
        Map<String, Integer> gc = new HashMap<>();
        j.queryForList("select f.genres from film_status s join films f on f.id = s.film_id where s.user_id = ? and s.watched = true", String.class, id)
                .forEach(g -> ReadModel.splitGenres(g).forEach(x -> gc.merge(x, 1, Integer::sum)));
        gc.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(3).forEach(e -> topGenres.add(e.getKey()));
        return new ProfileView(new UserBrief(id, u.getUsername(), u.getDisplayName()), u.getBio(), u.getCreatedAt().toLocalDate(),
                follows.countByFolloweeId(id), follows.countByFollowerId(id),
                viewer > 0 && follows.existsByFollowerIdAndFolloweeId(viewer, id), viewer == id, watched, thisYear, reviews,
                watchlist, lists, avg, ReadModel.histogram(ratings), rm.filmsByIds(favIds, viewer),
                rm.entries(viewer, "where e.user_id = ? order by e.watched_on desc, e.id desc limit 6", id), topGenres);
    }

    private int count(String sql, Object... args) {
        Integer c = rm.jdbc.queryForObject(sql, Integer.class, args);
        return c == null ? 0 : c;
    }

    @Transactional
    public void updateProfile(long userId, ProfileReq r) {
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        u.setDisplayName(r.displayName().trim());
        u.setBio(r.bio() == null || r.bio().isBlank() ? null : r.bio().trim());
        users.save(u);
    }

    @Transactional
    public List<FilmView> setFavorites(long userId, FavoritesReq r) {
        List<Long> ids = r.filmIds() == null ? List.of() : r.filmIds().stream().distinct().toList();
        for (Long id : ids) if (!films.existsById(id)) throw ApiException.notFound("Film");
        favorites.deleteByUserId(userId);
        favorites.flush();
        int pos = 1;
        for (Long id : ids) {
            Favorite f = new Favorite();
            f.setUserId(userId);
            f.setFilmId(id);
            f.setSortOrder(pos++);
            favorites.save(f);
        }
        return rm.filmsByIds(ids, userId);
    }

    /** status: watched | liked | watchlist | rated */
    public List<FilmView> filmsByStatus(String username, String status, long viewer) {
        long id = rm.userIdByUsername(username);
        String col = switch (status) {
            case "watched" -> "s.watched = true";
            case "liked" -> "s.liked = true";
            case "watchlist" -> "s.watchlist = true";
            default -> throw ApiException.bad("Unknown status");
        };
        List<Long> ids = rm.jdbc.queryForList("select s.film_id from film_status s join films f on f.id = s.film_id where s.user_id = ? and "
                + col + " order by f.title", Long.class, id);
        return rm.filmsByIds(ids, viewer);
    }
}
