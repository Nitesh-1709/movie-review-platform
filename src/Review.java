import java.sql.Timestamp;

/**
 * Entity class for the reviews table.
 * userName and movieTitle are filled by JOIN queries so reviews can be
 * displayed without extra lookups.
 */
public final class Review {

    private int reviewId;
    private int userId;
    private int movieId;
    private double rating;
    private String reviewText;
    private Timestamp reviewDate;

    private String userName;     // from JOIN users
    private String movieTitle;   // from JOIN movies

    public Review(int reviewId, int userId, int movieId, double rating, String reviewText) {
        this.reviewId = reviewId;
        this.userId = userId;
        this.movieId = movieId;
        setRating(rating);
        setReviewText(reviewText);
    }

    public int getReviewId() { return reviewId; }
    public void setReviewId(int reviewId) { this.reviewId = reviewId; }

    public int getUserId() { return userId; }
    public int getMovieId() { return movieId; }

    public double getRating() { return rating; }
    /** Rating must be 1 to 10 (one decimal place allowed, e.g. 8.5). */
    public void setRating(double rating) {
        if (Double.isNaN(rating) || rating < 1 || rating > 10) {
            throw new IllegalArgumentException("Rating must be between 1 and 10.");
        }
        this.rating = Math.round(rating * 10) / 10.0;
    }

    public String getReviewText() { return reviewText; }
    public void setReviewText(String reviewText) {
        if (reviewText != null && reviewText.length() > 2000) {
            throw new IllegalArgumentException("Review text must be at most 2000 characters.");
        }
        this.reviewText = (reviewText == null || reviewText.isBlank()) ? null : reviewText.trim();
    }

    public Timestamp getReviewDate() { return reviewDate; }
    public void setReviewDate(Timestamp reviewDate) { this.reviewDate = reviewDate; }

    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }

    public String getMovieTitle() { return movieTitle; }
    public void setMovieTitle(String movieTitle) { this.movieTitle = movieTitle; }
}
