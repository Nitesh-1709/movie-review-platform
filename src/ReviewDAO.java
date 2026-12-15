import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO for the reviews table. Permission checks live here (through
 * Account.canManageReview) so that no caller can bypass them.
 */
public class ReviewDAO {

    /** Thrown when the user already reviewed the movie; Main then offers to update instead. */
    public static class DuplicateReviewException extends AppException {
        private static final long serialVersionUID = 1L;

        public DuplicateReviewException() {
            super("You have already reviewed this movie.");
        }
    }

    /** Columns shared by all review lists; INNER JOIN is safe because both FKs are NOT NULL. */
    private static final String JOINED_SELECT =
            "SELECT r.review_id, r.user_id, r.movie_id, r.rating, r.review_text, r.review_date, "
          + "u.name AS user_name, m.title AS movie_title "
          + "FROM reviews r "
          + "INNER JOIN users u ON u.user_id = r.user_id "
          + "INNER JOIN movies m ON m.movie_id = r.movie_id ";

    // ------------------------------------------------------------------ CREATE

    /** Saves a new review. A second review by the same user for the same movie is rejected. */
    public int addReview(Review review) throws SQLException, AppException {
        String sql = "INSERT INTO reviews (user_id, movie_id, rating, review_text) VALUES (?, ?, ?, ?)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, review.getUserId());
            ps.setInt(2, review.getMovieId());
            ps.setDouble(3, review.getRating());
            ps.setString(4, review.getReviewText());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                review.setReviewId(keys.getInt(1));
                return review.getReviewId();
            }
        } catch (SQLIntegrityConstraintViolationException e) {
            // MySQL error 1062 = UNIQUE(user_id, movie_id); 1452 = foreign key (movie/user missing)
            if (e.getErrorCode() == 1062) {
                throw new DuplicateReviewException();
            }
            throw new AppException("The movie or user for this review does not exist.");
        }
    }

    // -------------------------------------------------------------------- READ

    /** Reviews of one movie, newest first, with the reviewer's name (INNER JOIN). */
    public List<Review> getReviewsForMovie(int movieId) throws SQLException, AppException {
        return query("WHERE r.movie_id = ? ORDER BY r.review_date DESC, r.review_id DESC", movieId);
    }

    /** A user's own history, with movie titles (INNER JOIN). */
    public List<Review> getReviewsByUser(int userId) throws SQLException, AppException {
        return query("WHERE r.user_id = ? ORDER BY r.review_date DESC, r.review_id DESC", userId);
    }

    /** Admin view of every review. */
    public List<Review> getAllReviews() throws SQLException, AppException {
        return query("ORDER BY r.review_date DESC, r.review_id DESC");
    }

    public Review getById(int reviewId) throws SQLException, AppException {
        List<Review> list = query("WHERE r.review_id = ?", reviewId);
        if (list.isEmpty()) {
            throw new AppException("No review found with ID " + reviewId + ".");
        }
        return list.get(0);
    }

    /** The user's review of one movie, or null if they have not reviewed it. */
    public Review findByUserAndMovie(int userId, int movieId) throws SQLException, AppException {
        List<Review> list = query("WHERE r.user_id = ? AND r.movie_id = ?", userId, movieId);
        return list.isEmpty() ? null : list.get(0);
    }

    // ------------------------------------------------------------------ UPDATE

    /** Changes rating and text. Only the owner (or an admin) may do this. */
    public void updateReview(int reviewId, double rating, String text, Account actor)
            throws SQLException, AppException {
        Review existing = getById(reviewId);
        if (!actor.canManageReview(existing)) {      // polymorphic permission check
            throw new AppException("You can only edit your own reviews.");
        }
        try {
            existing.setRating(rating);               // validates 1-10 and text length
            existing.setReviewText(text);
        } catch (IllegalArgumentException e) {
            throw new AppException(e.getMessage());
        }
        String sql = "UPDATE reviews SET rating = ?, review_text = ? WHERE review_id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setDouble(1, existing.getRating());
            ps.setString(2, existing.getReviewText());
            ps.setInt(3, reviewId);
            ps.executeUpdate();
        }
    }

    // ------------------------------------------------------------------ DELETE

    /** Deletes a review. Only the owner (or an admin) may do this. */
    public void deleteReview(int reviewId, Account actor) throws SQLException, AppException {
        Review existing = getById(reviewId);
        if (!actor.canManageReview(existing)) {
            throw new AppException("You can only delete your own reviews.");
        }
        String sql = "DELETE FROM reviews WHERE review_id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, reviewId);
            ps.executeUpdate();
        }
    }

    // ----------------------------------------------------------------- helpers

    /** JOINED_SELECT + a fixed tail written in this class; values are bound as parameters. */
    private List<Review> query(String tail, Object... params) throws SQLException, AppException {
        List<Review> reviews = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(JOINED_SELECT + tail)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Review r = new Review(rs.getInt("review_id"), rs.getInt("user_id"),
                            rs.getInt("movie_id"), rs.getDouble("rating"), rs.getString("review_text"));
                    r.setReviewDate(rs.getTimestamp("review_date"));
                    r.setUserName(rs.getString("user_name"));
                    r.setMovieTitle(rs.getString("movie_title"));
                    reviews.add(r);
                }
            }
        }
        return reviews;
    }
}
