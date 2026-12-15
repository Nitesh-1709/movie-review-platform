import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Creates JDBC connections to MySQL.
 * Settings come from environment variables so that no password is ever
 * written in the source code:
 *   DB_URL      (optional, default jdbc:mysql://localhost:3306/movie_review_db)
 *   DB_USER     (required)
 *   DB_PASSWORD (required)
 */
public final class DBConnection {

    private static final String DEFAULT_URL = "jdbc:mysql://localhost:3306/movie_review_db";

    private DBConnection() { }   // utility class: no objects needed

    /** Opens a NEW connection. Callers must close it (use try-with-resources). */
    public static Connection getConnection() throws SQLException, AppException {
        String url = System.getenv("DB_URL");
        String user = System.getenv("DB_USER");
        String password = System.getenv("DB_PASSWORD");

        if (url == null || url.isBlank()) {
            url = DEFAULT_URL;
        }
        if (user == null || user.isBlank() || password == null) {
            throw new AppException(
                "Database settings are missing. Set DB_USER and DB_PASSWORD (and optionally DB_URL).\n"
              + "  PowerShell example:\n"
              + "    $env:DB_USER = \"root\"\n"
              + "    $env:DB_PASSWORD = \"your-mysql-password\"");
        }

        try {
            return DriverManager.getConnection(url, user, password);
        } catch (SQLException e) {
            // Turn the most common failures into messages a student can act on.
            String state = e.getSQLState() == null ? "" : e.getSQLState();
            if (e.getErrorCode() == 1045) {
                throw new AppException("MySQL rejected the username/password (check DB_USER and DB_PASSWORD).");
            } else if (e.getErrorCode() == 1049) {
                throw new AppException("Database not found. Run database.sql first: mysql -u root -p < database.sql");
            } else if (state.startsWith("08")) {
                throw new AppException("Cannot reach the MySQL server. Is the MySQL80 service running? (URL: " + url + ")");
            }
            throw e;
        }
    }

    /** Quick connectivity check used when the application starts. */
    public static void testConnection() throws SQLException, AppException {
        try (Connection con = getConnection()) {
            if (!con.isValid(3)) {
                throw new AppException("Connected to MySQL but the connection is not valid.");
            }
        }
    }
}
