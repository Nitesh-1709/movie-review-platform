/**
 * A "business rule" error that is safe to show to the user directly,
 * e.g. "Movie not found" or "Invalid email or password".
 * It is a checked exception, so the compiler forces us to handle it.
 */
public class AppException extends Exception {

    private static final long serialVersionUID = 1L;
    public AppException(String message) {
        super(message);
    }
}
