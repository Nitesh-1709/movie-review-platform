import java.time.Year;

/**
 * Entity class for the movies table.
 * avgRating and reviewCount are not columns: they are filled by the
 * aggregate queries (AVG / COUNT) in MovieDAO. avgRating stays null for
 * a movie with no reviews - we never invent a rating.
 */
public final class Movie {

    private int movieId;
    private String title;
    private String genre;
    private String language;
    private int releaseYear;
    private String director;
    private String description;

    private Double avgRating;   // null = not rated yet
    private int reviewCount;

    /** Empty movie, filled field by field through the validating setters. */
    public Movie() { }

    public Movie(int movieId, String title, String genre, String language,
                 int releaseYear, String director, String description) {
        this.movieId = movieId;
        setTitle(title);
        setGenre(genre);
        setLanguage(language);
        setReleaseYear(releaseYear);
        setDirector(director);
        setDescription(description);
    }

    public int getMovieId() { return movieId; }
    public void setMovieId(int movieId) { this.movieId = movieId; }

    public String getTitle() { return title; }
    public void setTitle(String title) {
        if (title == null || title.trim().isEmpty()) {
            throw new IllegalArgumentException("Movie title cannot be empty.");
        }
        if (title.trim().length() > 150) {
            throw new IllegalArgumentException("Title must be at most 150 characters.");
        }
        this.title = title.trim();
    }

    public String getGenre() { return genre; }
    public void setGenre(String genre) {
        this.genre = requireText(genre, "Genre", 80);
    }

    public String getLanguage() { return language; }
    public void setLanguage(String language) {
        this.language = requireText(language, "Language", 50);
    }

    public int getReleaseYear() { return releaseYear; }
    public void setReleaseYear(int year) {
        int maxYear = Year.now().getValue() + 5;    // allow upcoming releases
        if (year < 1888 || year > maxYear) {         // first film was made in 1888
            throw new IllegalArgumentException("Release year must be between 1888 and " + maxYear + ".");
        }
        this.releaseYear = year;
    }

    public String getDirector() { return director; }
    public void setDirector(String director) {
        if (director != null && director.trim().length() > 100) {
            throw new IllegalArgumentException("Director name must be at most 100 characters.");
        }
        this.director = (director == null || director.isBlank()) ? null : director.trim();
    }

    public String getDescription() { return description; }
    public void setDescription(String description) {
        this.description = (description == null || description.isBlank()) ? null : description.trim();
    }

    public Double getAvgRating() { return avgRating; }
    public void setAvgRating(Double avgRating) { this.avgRating = avgRating; }

    public int getReviewCount() { return reviewCount; }
    public void setReviewCount(int reviewCount) { this.reviewCount = reviewCount; }

    /** Text such as "8.5/10" or "No ratings yet". */
    public String getRatingText() {
        return avgRating == null ? "No ratings yet" : String.format("%.1f/10", avgRating);
    }

    private static String requireText(String value, String field, int maxLength) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " cannot be empty.");
        }
        if (value.trim().length() > maxLength) {
            throw new IllegalArgumentException(field + " must be at most " + maxLength + " characters.");
        }
        return value.trim();
    }
}
