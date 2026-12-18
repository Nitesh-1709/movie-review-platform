package app.frameline.dto;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** All request and response shapes of the JSON API. */
public final class Dto {
    private Dto() {}

    // ---------- responses ----------
    public record UserBrief(long id, String username, String displayName) {}

    public record Me(long id, String username, String displayName, String email, String role, boolean tasteDone,
                     long unreadNotifications) {}

    public record FilmView(long id, String title, Integer year, List<String> genres, String language, String director,
                           String description, double avgRating, int ratingCount,
                           boolean watched, boolean liked, boolean watchlist,
                           String posterPath, String backdropPath, java.time.LocalDate releaseDate, Integer runtime,
                           String tagline, Double tmdbRating, String trailerKey) {}

    public record FilmDetail(FilmView film, List<Integer> histogram, int watchedCount, int likedCount,
                             int watchlistCount, Double myRating) {}

    public record EntryView(long id, long userId, String username, String displayName, long filmId, String filmTitle,
                            Integer filmYear, Double rating, String review, LocalDate watchedOn, boolean rewatch,
                            boolean spoiler, int likes, int comments, boolean likedByMe, boolean viewerWatched,
                            LocalDateTime createdAt) {}

    public record CommentView(long id, long entryId, long userId, String username, String displayName, String body,
                              LocalDateTime createdAt) {}

    public record NotificationView(long id, String type, UserBrief actor, Long entryId, String filmTitle, boolean read,
                                   LocalDateTime createdAt) {}

    public record ListSummary(long id, long userId, String username, String displayName, String title,
                              String description, boolean ranked, int filmCount, int likes, boolean likedByMe,
                              List<FilmView> preview, LocalDateTime createdAt) {}

    public record ListItemView(int position, String note, FilmView film) {}

    public record ListDetail(ListSummary summary, List<ListItemView> items) {}

    public record ProfileView(UserBrief user, String bio, LocalDate joined, long followers, long following,
                              boolean followedByMe, boolean me, int filmsWatched, int watchedThisYear, int reviews,
                              int watchlist, int lists, Double avgRating, List<Integer> ratingHistogram,
                              List<FilmView> favorites, List<EntryView> recent, List<String> topGenres) {}

    public record Recommendation(FilmView film, double score, List<String> reasons) {}

    public record Page<T>(List<T> items, long total, int page, int size) {}

    public record NameCount(String name, int count) {}

    public record YearStats(int year, List<Integer> years, int logs, int films, int rewatches, int reviews,
                            Double avgRating, List<Integer> ratingDistribution, List<NameCount> topGenres,
                            List<NameCount> topDirectors, List<NameCount> languages, List<NameCount> decades,
                            List<Integer> perMonth, String busiestMonth, List<EntryView> highestRated,
                            EntryView first, EntryView last, int likesReceived, Integer longestStreak) {}

    public record Facets(List<String> genres, List<String> languages, List<String> directors, List<Integer> decades) {}

    public record AdminUser(long id, String username, String displayName, String email, String role, boolean enabled,
                            boolean locked, int failedAttempts, LocalDateTime createdAt) {}

    // ---------- requests ----------
    public record RegisterReq(
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9_]{3,20}$", message = "Username must be 3-20 letters, digits or _") String username,
            @NotBlank @Email @Size(max = 120) String email,
            @NotBlank @Size(max = 60) String displayName,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(max = 150) String securityQuestion,
            @NotBlank @Size(max = 100) String securityAnswer) {}

    /** portal is "USER" (member sign-in) or "ADMIN" (admin sign-in); null accepts either, for API clients. */
    public record LoginReq(@NotBlank String username, @NotBlank String password, String portal) {}

    public record GoogleReq(@NotBlank String credential) {}

    public record ForgotQuestionReq(@NotBlank String username) {}

    public record ForgotResetReq(@NotBlank String username, @NotBlank String answer,
                                 @NotBlank @Size(min = 8, max = 72) String newPassword) {}

    public record ChangePasswordReq(@NotBlank String currentPassword, @NotBlank @Size(min = 8, max = 72) String newPassword) {}

    public record TasteReq(List<String> genres, List<String> languages) {}

    public record DiaryReq(@NotNull Long filmId, Double rating, @Size(max = 5000) String review, LocalDate watchedOn,
                           boolean rewatch, boolean spoiler, Boolean liked) {}

    public record StatusReq(Boolean watched, Boolean liked, Boolean watchlist) {}

    public record CommentReq(@NotBlank @Size(max = 1000) String body) {}

    public record ProfileReq(@NotBlank @Size(max = 60) String displayName, @Size(max = 400) String bio) {}

    public record FavoritesReq(@Size(max = 4) List<Long> filmIds) {}

    public record ListReq(@NotBlank @Size(max = 120) String title, @Size(max = 1000) String description, boolean ranked,
                          List<Long> filmIds) {}

    public record ListItemReq(@NotNull Long filmId, @Size(max = 300) String note) {}

    public record ReorderReq(@NotNull List<Long> filmIds) {}

    public record FilmReq(@NotBlank @Size(max = 150) String title, @Size(max = 120) String genres,
                          @Size(max = 50) String language, @Min(1888) @Max(2100) Integer releaseYear,
                          @Size(max = 150) String director, @Size(max = 4000) String description) {}

    public record AdminUserReq(String role, Boolean enabled, Boolean unlock) {}

    public static Map<String, Object> msg(String m) {
        return Map.of("message", m);
    }
}
