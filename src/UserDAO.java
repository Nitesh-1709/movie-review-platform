import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO (Data Access Object) for the users table.
 * All SQL about users lives here; the rest of the program never writes SQL for users.
 */
public class UserDAO {

    private static final int MIN_PASSWORD_LENGTH = 6;
    /** After this many wrong passwords / security answers in a row the account is locked ... */
    public static final int MAX_FAILED_ATTEMPTS = 5;
    /** ... for this many minutes. Stops someone from guessing passwords forever. */
    public static final int LOCK_MINUTES = 5;

    /** Registers a normal user (role USER). */
    public User register(String name, String email, String password) throws SQLException, AppException {
        return (User) insertAccount(name, email, password, false);
    }

    /** Creates an administrator (used once, at first start, by Main). */
    public Admin createAdmin(String name, String email, String password) throws SQLException, AppException {
        return (Admin) insertAccount(name, email, password, true);
    }

    private Account insertAccount(String name, String email, String password, boolean admin)
            throws SQLException, AppException {
        Account account;
        try {
            // Constructing the object runs all validation (name, email format).
            account = admin ? new Admin(0, name, email) : new User(0, name, email);
        } catch (IllegalArgumentException e) {
            throw new AppException(e.getMessage());
        }
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new AppException("Password must be at least " + MIN_PASSWORD_LENGTH + " characters.");
        }

        String sql = "INSERT INTO users (name, email, password_hash, role) VALUES (?, ?, ?, ?)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, account.getName());
            ps.setString(2, account.getEmail());
            ps.setString(3, PasswordUtil.hash(password));   // hashed, never plain text
            ps.setString(4, account.getRole());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    account.setId(keys.getInt(1));
                }
            }
            return account;
        } catch (SQLIntegrityConstraintViolationException e) {
            // UNIQUE(email) was violated
            throw new AppException("An account with this email already exists.");
        }
    }

    /**
     * Checks the email/password. Returns a User or an Admin object depending on
     * the stored role. The same message is used for "no such email" and "wrong
     * password" so an attacker cannot discover which emails are registered.
     */
    public Account login(String email, String password) throws SQLException, AppException {
        String key = email == null ? "" : email.trim().toLowerCase();
        String sql = "SELECT user_id, name, email, password_hash, role FROM users WHERE email = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int userId = rs.getInt("user_id");
                    checkNotLocked(userId);                       // locked accounts cannot log in at all
                    if (password != null && PasswordUtil.verify(password, rs.getString("password_hash"))) {
                        clearFailures(userId);
                        return buildAccount(rs);
                    }
                    recordFailure(userId);                        // wrong password: count it
                }
            }
        }
        throw new AppException("Invalid email or password.");
    }

    /** Logged-in user changes their own password; the current password must be correct. */
    public void changePassword(Account account, String currentPassword, String newPassword)
            throws SQLException, AppException {
        checkPasswordLength(newPassword);
        String sql = "SELECT password_hash FROM users WHERE user_id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, account.getId());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || currentPassword == null
                        || !PasswordUtil.verify(currentPassword, rs.getString(1))) {
                    throw new AppException("Your current password is not correct. Nothing was changed.");
                }
            }
        }
        if (newPassword.equals(currentPassword)) {
            throw new AppException("The new password must be different from the current one.");
        }
        String update = "UPDATE users SET password_hash = ? WHERE user_id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(update)) {
            ps.setString(1, PasswordUtil.hash(newPassword));
            ps.setInt(2, account.getId());
            ps.executeUpdate();
        }
    }

    // ============================================================ ACCOUNT LOCK

    /** Throws if the account is locked; the time is compared inside MySQL, so time zones cannot cause mistakes. */
    private void checkNotLocked(int userId) throws SQLException, AppException {
        String sql = "SELECT TIMESTAMPDIFF(SECOND, NOW(), locked_until) FROM users "
                   + "WHERE user_id = ? AND locked_until IS NOT NULL AND locked_until > NOW()";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    long minutes = Math.max(1, (rs.getLong(1) + 59) / 60);
                    throw new AppException("Too many failed attempts. This account is locked for "
                            + minutes + " more minute(s). Try again later.");
                }
            }
        }
    }

    /** One more wrong password/answer; at MAX_FAILED_ATTEMPTS the account is locked for LOCK_MINUTES. */
    private void recordFailure(int userId) throws SQLException, AppException {
        String sql = "UPDATE users SET "
                   + "locked_until = IF(failed_logins + 1 >= ?, NOW() + INTERVAL ? MINUTE, locked_until), "
                   + "failed_logins = IF(failed_logins + 1 >= ?, 0, failed_logins + 1) "
                   + "WHERE user_id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, MAX_FAILED_ATTEMPTS);
            ps.setInt(2, LOCK_MINUTES);
            ps.setInt(3, MAX_FAILED_ATTEMPTS);
            ps.setInt(4, userId);
            ps.executeUpdate();
        }
    }

    private void clearFailures(int userId) throws SQLException, AppException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "UPDATE users SET failed_logins = 0, locked_until = NULL WHERE user_id = ?")) {
            ps.setInt(1, userId);
            ps.executeUpdate();
        }
    }

    /** user_id of a normal user, or -1. */
    private int findUserId(String email) throws SQLException, AppException {
        String sql = "SELECT user_id FROM users WHERE email = ? AND role = 'USER'";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, email == null ? "" : email.trim().toLowerCase());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : -1;
            }
        }
    }

    public boolean emailExists(String email) throws SQLException, AppException {
        String sql = "SELECT 1 FROM users WHERE email = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, email == null ? "" : email.trim().toLowerCase());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public boolean adminExists() throws SQLException, AppException {
        String sql = "SELECT COUNT(*) FROM users WHERE role = 'ADMIN'";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() && rs.getInt(1) > 0;
        }
    }

    public Account getById(int userId) throws SQLException, AppException {
        String sql = "SELECT user_id, name, email, role FROM users WHERE user_id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return buildAccount(rs);
                }
            }
        }
        throw new AppException("No user found with ID " + userId + ".");
    }

    /**
     * Admin report: every user with how many reviews they wrote.
     * LEFT JOIN keeps users who have written no reviews (count = 0).
     * Each row = {id, name, email, role, reviewCount}.
     */
    public List<String[]> getAllUsersWithReviewCount() throws SQLException, AppException {
        String sql = "SELECT u.user_id, u.name, u.email, u.role, COUNT(r.review_id) AS review_count "
                   + "FROM users u LEFT JOIN reviews r ON r.user_id = u.user_id "
                   + "GROUP BY u.user_id, u.name, u.email, u.role "
                   + "ORDER BY u.user_id";
        List<String[]> rows = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                rows.add(new String[] {
                    String.valueOf(rs.getInt("user_id")), rs.getString("name"),
                    rs.getString("email"), rs.getString("role"),
                    String.valueOf(rs.getInt("review_count"))
                });
            }
        }
        return rows;
    }

    // ======================================================= FORGOT PASSWORD

    /** The questions a user can pick from when registering. */
    public static final String[] SECURITY_QUESTIONS = {
        "What is the name of your first school?",
        "What is your favourite movie?",
        "In which city were you born?",
        "What was the name of your first pet?"
    };

    /**
     * Adds the newer users columns (Forgot Password + account lock) to an older database
     * that does not have them yet, so existing data keeps working without re-running database.sql.
     */
    public void ensureSchemaUpdates() throws SQLException, AppException {
        String[][] columns = {
            {"security_question",    "VARCHAR(200) NULL"},
            {"security_answer_hash", "VARCHAR(255) NULL"},
            {"failed_logins",        "INT NOT NULL DEFAULT 0"},
            {"locked_until",         "DATETIME NULL"}
        };
        try (Connection con = DBConnection.getConnection()) {
            DatabaseMetaData meta = con.getMetaData();
            for (String[] col : columns) {
                boolean exists;
                try (ResultSet rs = meta.getColumns(con.getCatalog(), null, "users", col[0])) {
                    exists = rs.next();
                }
                if (!exists) {
                    // Fixed names from the array above, never user input.
                    try (Statement st = con.createStatement()) {
                        st.executeUpdate("ALTER TABLE users ADD COLUMN " + col[0] + " " + col[1]);
                    }
                }
            }
        }
    }

    /** Saves (or replaces) the security question and the HASHED answer for a user. */
    public void setSecurityQuestion(int userId, String question, String answer)
            throws SQLException, AppException {
        String clean = normaliseAnswer(answer);
        if (question == null || question.isBlank() || clean.isEmpty()) {
            throw new AppException("Security question and answer cannot be empty.");
        }
        String sql = "UPDATE users SET security_question = ?, security_answer_hash = ? WHERE user_id = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, question);
            ps.setString(2, PasswordUtil.hash(clean));      // hashed like a password
            ps.setInt(3, userId);
            if (ps.executeUpdate() == 0) {
                throw new AppException("No user found with ID " + userId + ".");
            }
        }
    }

    /**
     * Step 1 of "Forgot Password": returns the security question of a normal user.
     * Unknown emails, admin accounts and accounts without a question all get the
     * same message, so this cannot be used to find out which emails exist.
     */
    public String getSecurityQuestion(String email) throws SQLException, AppException {
        int userId = findUserId(email);
        if (userId > 0) {
            checkNotLocked(userId);
        }
        String sql = "SELECT security_question FROM users WHERE email = ? AND role = 'USER'";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, email == null ? "" : email.trim().toLowerCase());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next() && rs.getString(1) != null) {
                    return rs.getString(1);
                }
            }
        }
        throw new AppException("Password reset is not available for this email. "
                + "If you have an account, ask the administrator to reset your password.");
    }

    /** Step 2 of "Forgot Password": checks the answer and, if it is right, sets the new password. */
    public void resetPasswordWithAnswer(String email, String answer, String newPassword)
            throws SQLException, AppException {
        checkPasswordLength(newPassword);
        String key = email == null ? "" : email.trim().toLowerCase();
        int userId = findUserId(key);
        if (userId > 0) {
            checkNotLocked(userId);
        }
        String sql = "SELECT security_answer_hash FROM users WHERE email = ? AND role = 'USER'";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                String stored = rs.next() ? rs.getString(1) : null;
                if (stored == null || !PasswordUtil.verify(normaliseAnswer(answer), stored)) {
                    throw new AppException("Incorrect answer to the security question.");
                }
            }
        }
        updatePassword(key, newPassword, false);
    }

    /** True if the answer matches (used to give the user a few tries before asking for a new password). */
    public boolean checkSecurityAnswer(String email, String answer) throws SQLException, AppException {
        int userId = findUserId(email);
        if (userId < 0) {
            return false;
        }
        checkNotLocked(userId);                     // a locked account cannot keep guessing answers
        String sql = "SELECT security_answer_hash FROM users WHERE user_id = ?";
        String stored;
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                stored = rs.next() ? rs.getString(1) : null;
            }
        }
        boolean ok = stored != null && PasswordUtil.verify(normaliseAnswer(answer), stored);
        if (!ok) {
            recordFailure(userId);                  // wrong answers count like wrong passwords
        }
        return ok;
    }

    /** Admin tool: sets a new password for a normal user (for users with no security question). */
    public void adminResetPassword(Account admin, String email, String newPassword)
            throws SQLException, AppException {
        if (admin == null || !admin.isAdmin()) {
            throw new AppException("Only an administrator can reset another user's password.");
        }
        checkPasswordLength(newPassword);
        updatePassword(email == null ? "" : email.trim().toLowerCase(), newPassword, true);
    }

    private void updatePassword(String email, String newPassword, boolean reportMissing)
            throws SQLException, AppException {
        String sql = "UPDATE users SET password_hash = ?, failed_logins = 0, locked_until = NULL "
                   + "WHERE email = ? AND role = 'USER'";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, PasswordUtil.hash(newPassword));
            ps.setString(2, email);
            if (ps.executeUpdate() == 0 && reportMissing) {
                throw new AppException("No normal user found with email " + email + ".");
            }
        }
    }

    private void checkPasswordLength(String password) throws AppException {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new AppException("Password must be at least " + MIN_PASSWORD_LENGTH + " characters.");
        }
    }

    /** "  Chennai " and "chennai" count as the same answer. */
    private static String normaliseAnswer(String answer) {
        return answer == null ? "" : answer.trim().replaceAll("\\s+", " ").toLowerCase();
    }

    /** Polymorphism in use: the role column decides which subclass we create. */
    private Account buildAccount(ResultSet rs) throws SQLException {
        int id = rs.getInt("user_id");
        String name = rs.getString("name");
        String email = rs.getString("email");
        return "ADMIN".equals(rs.getString("role"))
                ? new Admin(id, name, email)
                : new User(id, name, email);
    }
}
