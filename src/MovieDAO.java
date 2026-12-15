import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO for the movies table, including the aggregate (AVG / COUNT) queries.
 * Every user-supplied value is passed with "?" placeholders (PreparedStatement),
 * never concatenated into the SQL text.
 */
public class MovieDAO {

    /**
     * Base query used by every movie list.
     * LEFT JOIN keeps movies that have NO reviews: for them COUNT = 0 and AVG = NULL
     * (an INNER JOIN would silently drop them).
     */
    private static final String STATS_SELECT =
            "SELECT m.movie_id, m.title, m.genre, m.language, m.release_year, m.director, m.description, "
          + "AVG(r.rating) AS avg_rating, COUNT(r.review_id) AS review_count "
          + "FROM movies m LEFT JOIN reviews r ON r.movie_id = m.movie_id ";

    // ------------------------------------------------------------------ CREATE

    /** Inserts a movie and returns its new ID. */
    public int addMovie(Movie movie) throws SQLException, AppException {
        if (movie.getTitle() == null || movie.getGenre() == null
                || movie.getLanguage() == null || movie.getReleaseYear() == 0) {
            throw new AppException("Title, genre, language and release year are required.");
        }
        String sql = "INSERT INTO movies (title, genre, language, release_year, director, description) "
                   + "VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, movie.getTitle());
            ps.setString(2, movie.getGenre());
            ps.setString(3, movie.getLanguage());
            ps.setInt(4, movie.getReleaseYear());
            ps.setString(5, movie.getDirector());
            ps.setString(6, movie.getDescription());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                movie.setMovieId(keys.getInt(1));
                return movie.getMovieId();
            }
        } catch (SQLIntegrityConstraintViolationException e) {
            throw new AppException("A movie with this title and release year already exists.");
        }
    }

    // -------------------------------------------------------------------- READ

    /** One movie with its rating statistics; throws if the ID does not exist. */
    public Movie getById(int movieId) throws SQLException, AppException {
        List<Movie> list = list("WHERE m.movie_id = ? ", "", movieId);
        if (list.isEmpty()) {
            throw new AppException("No movie found with ID " + movieId + ".");
        }
        return list.get(0);
    }

    public List<Movie> getAll() throws SQLException, AppException {
        return list("", "ORDER BY m.title");
    }

    /** WHERE title LIKE '%text%'  (partial, case-insensitive match) */
    public List<Movie> searchByTitle(String text) throws SQLException, AppException {
        requireText(text, "Search text");
        return list("WHERE m.title LIKE ? ", "ORDER BY m.title", like(text));
    }

    /** WHERE genre LIKE '%text%' */
    public List<Movie> filterByGenre(String genre) throws SQLException, AppException {
        requireText(genre, "Genre");
        return list("WHERE m.genre LIKE ? ", "ORDER BY m.title", like(genre));
    }

    /** WHERE language LIKE '%text%' */
    public List<Movie> filterByLanguage(String language) throws SQLException, AppException {
        requireText(language, "Language");
        return list("WHERE m.language LIKE ? ", "ORDER BY m.title", like(language));
    }

    /** WHERE release_year = ? */
    public List<Movie> filterByYear(int year) throws SQLException, AppException {
        return list("WHERE m.release_year = ? ", "ORDER BY m.title", year);
    }

    /**
     * How many "average" votes are mixed into every movie's score when ranking
     * (the IMDb Top 250 idea). Bigger = more reviews needed to reach the top.
     */
    public static final int WEIGHT_VOTES = 3;

    /**
     * Highest-rated movies, ranked FAIRLY with a weighted (Bayesian) score:
     *     score = (sum of ratings + m * C) / (number of reviews + m)
     * where C is the average rating of all reviews and m = WEIGHT_VOTES.
     * A movie with one 10/10 vote is pulled towards the overall average, so it no
     * longer beats a movie with 50 reviews averaging 9.5. The displayed rating is
     * still the plain average. HAVING COUNT >= minReviews (at least 1) means
     * unreviewed movies are never ranked (no fabricated rating).
     */
    public List<Movie> getTopRated(int minReviews, int limit) throws SQLException, AppException {
        return list("", "HAVING COUNT(r.review_id) >= ? "
                      + "ORDER BY (SUM(r.rating) + ? * (SELECT AVG(rating) FROM reviews)) "
                      + "       / (COUNT(r.review_id) + ?) DESC, "
                      + "review_count DESC, m.title LIMIT ?",
                Math.max(1, minReviews), WEIGHT_VOTES, WEIGHT_VOTES, Math.max(1, limit));
    }

    /** Movies with at least one review, most reviews first. */
    public List<Movie> getMostReviewed(int limit) throws SQLException, AppException {
        return list("", "HAVING COUNT(r.review_id) > 0 "
                      + "ORDER BY review_count DESC, avg_rating DESC, m.title LIMIT ?",
                Math.max(1, limit));
    }

    /** Distinct values of the genre or language column, used to help the user choose a filter. */
    public List<String> getDistinctValues(String column) throws SQLException, AppException {
        // The column name cannot be a "?" parameter, so only two fixed values are allowed.
        if (!column.equals("genre") && !column.equals("language")) {
            throw new IllegalArgumentException("Unsupported column");
        }
        String sql = "SELECT DISTINCT " + column + " FROM movies WHERE " + column + " IS NOT NULL ORDER BY 1";
        List<String> values = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                values.add(rs.getString(1));
            }
        }
        return values;
    }

    /**
     * Admin rating report: per movie review count, average, lowest and highest rating.
     * Rows = {id, title, reviews, avg, min, max}; "-" where a movie has no reviews.
     */
    public List<String[]> getRatingReport() throws SQLException, AppException {
        String sql = "SELECT m.movie_id, m.title, COUNT(r.review_id) AS cnt, "
                   + "AVG(r.rating) AS avg_r, MIN(r.rating) AS min_r, MAX(r.rating) AS max_r "
                   + "FROM movies m LEFT JOIN reviews r ON r.movie_id = m.movie_id "
                   + "GROUP BY m.movie_id, m.title "
                   + "ORDER BY (AVG(r.rating) IS NULL), AVG(r.rating) DESC, m.title";   // unrated last
        List<String[]> rows = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                boolean rated = rs.getInt("cnt") > 0;
                rows.add(new String[] {
                    String.valueOf(rs.getInt("movie_id")), rs.getString("title"),
                    String.valueOf(rs.getInt("cnt")),
                    rated ? String.format("%.2f", rs.getDouble("avg_r")) : "-",
                    rated ? String.format("%.1f", rs.getDouble("min_r")) : "-",
                    rated ? String.format("%.1f", rs.getDouble("max_r")) : "-"
                });
            }
        }
        return rows;
    }

    /**
     * Statistics per genre: number of movies, number of reviews, average rating.
     * A movie stored as "Crime, Drama" counts once under Crime AND once under Drama
     * (grouping by the raw text would wrongly make "Crime, Drama" a genre of its own).
     * SQL sums the ratings per movie (GROUP BY), Java splits the genres and adds them up.
     * Rows = {genre, movies, reviews, avg}, best average first, unrated genres last.
     */
    public List<String[]> getGenreStats() throws SQLException, AppException {
        String sql = "SELECT m.genre, COUNT(r.review_id) AS reviews, COALESCE(SUM(r.rating), 0) AS total "
                   + "FROM movies m LEFT JOIN reviews r ON r.movie_id = m.movie_id "
                   + "GROUP BY m.movie_id, m.genre";
        // genre -> {movies, reviews, sum of ratings}; case-insensitive so "drama" and "Drama" merge
        java.util.Map<String, double[]> totals = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                for (String part : rs.getString("genre").split(",")) {
                    String genre = part.trim();
                    if (genre.isEmpty()) {
                        continue;
                    }
                    double[] t = totals.computeIfAbsent(genre, g -> new double[3]);
                    t[0] += 1;
                    t[1] += rs.getInt("reviews");
                    t[2] += rs.getDouble("total");
                }
            }
        }
        List<java.util.Map.Entry<String, double[]>> entries = new ArrayList<>(totals.entrySet());
        entries.sort((a, b) -> {
            double avgA = a.getValue()[1] > 0 ? a.getValue()[2] / a.getValue()[1] : -1;
            double avgB = b.getValue()[1] > 0 ? b.getValue()[2] / b.getValue()[1] : -1;
            return avgA != avgB ? Double.compare(avgB, avgA) : a.getKey().compareToIgnoreCase(b.getKey());
        });
        List<String[]> rows = new ArrayList<>();
        for (java.util.Map.Entry<String, double[]> e : entries) {
            double[] v = e.getValue();
            rows.add(new String[] {
                e.getKey(), String.valueOf((int) v[0]), String.valueOf((int) v[1]),
                v[1] > 0 ? String.format("%.2f", v[2] / v[1]) : "-"
            });
        }
        return rows;
    }

    // ------------------------------------------------------------------ UPDATE

    public void updateMovie(Movie movie) throws SQLException, AppException {
        String sql = "UPDATE movies SET title = ?, genre = ?, language = ?, release_year = ?, "
                   + "director = ?, description = ? WHERE movie_id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, movie.getTitle());
            ps.setString(2, movie.getGenre());
            ps.setString(3, movie.getLanguage());
            ps.setInt(4, movie.getReleaseYear());
            ps.setString(5, movie.getDirector());
            ps.setString(6, movie.getDescription());
            ps.setInt(7, movie.getMovieId());
            if (ps.executeUpdate() == 0) {
                throw new AppException("No movie found with ID " + movie.getMovieId() + ".");
            }
        } catch (SQLIntegrityConstraintViolationException e) {
            throw new AppException("Another movie with this title and release year already exists.");
        }
    }

    // ------------------------------------------------------------------ DELETE

    /**
     * Deletes a movie. The FK is ON DELETE RESTRICT, so MySQL refuses (error 1451)
     * if reviews still point at the movie - this protects review data from accidents.
     */
    public void deleteMovie(int movieId) throws SQLException, AppException {
        String sql = "DELETE FROM movies WHERE movie_id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, movieId);
            if (ps.executeUpdate() == 0) {
                throw new AppException("No movie found with ID " + movieId + ".");
            }
        } catch (SQLIntegrityConstraintViolationException e) {
            throw new AppException("This movie has reviews and cannot be deleted. "
                    + "Remove its reviews first (Admin > View All Reviews).");
        }
    }

    /**
     * Admin: deletes a movie TOGETHER with all its reviews, in one transaction.
     * Either both deletes succeed or nothing changes (commit / rollback).
     * Returns how many reviews were removed.
     */
    public int deleteMovieWithReviews(int movieId) throws SQLException, AppException {
        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try (PreparedStatement delReviews = con.prepareStatement("DELETE FROM reviews WHERE movie_id = ?");
                 PreparedStatement delMovie = con.prepareStatement("DELETE FROM movies WHERE movie_id = ?")) {
                delReviews.setInt(1, movieId);
                int removed = delReviews.executeUpdate();
                delMovie.setInt(1, movieId);
                if (delMovie.executeUpdate() == 0) {
                    con.rollback();
                    throw new AppException("No movie found with ID " + movieId + ".");
                }
                con.commit();
                return removed;
            } catch (SQLException e) {
                con.rollback();
                throw e;
            }
        }
    }

    // ----------------------------------------------------------------- helpers

    /**
     * Runs STATS_SELECT + where + "GROUP BY m.movie_id " + tail.
     * 'where' and 'tail' are fixed strings written in this class (never user input);
     * the user's values arrive only through 'params' and are bound as "?" values.
     */
    private List<Movie> list(String where, String tail, Object... params) throws SQLException, AppException {
        String sql = STATS_SELECT + where + "GROUP BY m.movie_id " + tail;
        List<Movie> movies = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    movies.add(mapRow(rs));
                }
            }
        }
        return movies;
    }

    private Movie mapRow(ResultSet rs) throws SQLException {
        Movie m = new Movie(rs.getInt("movie_id"), rs.getString("title"), rs.getString("genre"),
                rs.getString("language"), rs.getInt("release_year"),
                rs.getString("director"), rs.getString("description"));
        double avg = rs.getDouble("avg_rating");
        m.setAvgRating(rs.wasNull() ? null : avg);       // NULL average = no reviews
        m.setReviewCount(rs.getInt("review_count"));
        return m;
    }

    /** Wraps text for LIKE, escaping the characters % and _ so they are matched literally. */
    private static String like(String text) {
        String escaped = text.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    private static void requireText(String text, String field) throws AppException {
        if (text == null || text.trim().isEmpty()) {
            throw new AppException(field + " cannot be empty.");
        }
    }
}
