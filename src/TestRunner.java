import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.List;

/**
 * Automated checks for the DAO layer, run against the real MySQL database.
 * It creates its own test users/movie (names start with "ZZTEST") and removes
 * them again at the end, so your real data is untouched.
 *
 * Run:  java -cp "out;lib/mysql-connector-j-9.7.0.jar" TestRunner
 */
public class TestRunner {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws Exception {
        UserDAO userDAO = new UserDAO();
        MovieDAO movieDAO = new MovieDAO();
        ReviewDAO reviewDAO = new ReviewDAO();
        String tag = String.valueOf(System.currentTimeMillis());
        String email1 = "zztest1_" + tag + "@example.com";
        String email2 = "zztest2_" + tag + "@example.com";

        try {
            cleanup();   // in case an earlier run was interrupted
            userDAO.ensureSchemaUpdates();   // newer columns on an older database

            // 1. Register + 2/3. Login
            User u1 = userDAO.register("ZZTEST Rahul", email1, "secret123");
            User u2 = userDAO.register("ZZTEST Priya", email2, "secret456");
            check("1. Register a new user", u1.getId() > 0);
            check("   Duplicate email rejected", throwsApp(() -> userDAO.register("X", email1, "secret123")));
            check("   Invalid email rejected", throwsApp(() -> userDAO.register("X", "not-an-email", "secret123")));
            check("2. Login with correct password", userDAO.login(email1, "secret123").getId() == u1.getId());
            check("3. Incorrect password rejected", throwsApp(() -> userDAO.login(email1, "wrong-pass")));
            check("   Password is stored hashed", storedHashLooksHashed(email1));

            // Forgot Password: security question + answer, then admin reset
            check("   No security question yet -> reset refused", throwsApp(() -> userDAO.getSecurityQuestion(email1)));
            userDAO.setSecurityQuestion(u1.getId(), UserDAO.SECURITY_QUESTIONS[1], "  Inception ");
            check("   Security question is returned for the email", UserDAO.SECURITY_QUESTIONS[1].equals(userDAO.getSecurityQuestion(email1)));
            check("   Wrong security answer rejected", throwsApp(() -> userDAO.resetPasswordWithAnswer(email1, "Titanic", "newpass1")));
            userDAO.resetPasswordWithAnswer(email1, "inception", "newpass1");
            check("   Correct answer resets the password (case/space-insensitive)", userDAO.login(email1, "newpass1").getId() == u1.getId());
            check("   Old password no longer works", throwsApp(() -> userDAO.login(email1, "secret123")));
            check("   Non-admin cannot reset another user's password", throwsApp(() -> userDAO.adminResetPassword(u2, email1, "hacked1")));
            userDAO.adminResetPassword(new Admin(0, "ZZTEST Admin", "zzadmin@example.com"), email1, "secret123");
            check("   Admin can reset a user's password", userDAO.login(email1, "secret123").getId() == u1.getId());

            // Account lock after too many wrong passwords
            for (int i = 0; i < UserDAO.MAX_FAILED_ATTEMPTS; i++) {
                throwsApp(() -> userDAO.login(email2, "wrong-pass"));
            }
            check("   Account locked after " + UserDAO.MAX_FAILED_ATTEMPTS + " wrong passwords (even the right one is refused)",
                    throwsApp(() -> userDAO.login(email2, "secret456")));
            check("   Locked account cannot use Forgot Password either", throwsApp(() -> userDAO.getSecurityQuestion(email2)));
            userDAO.adminResetPassword(new Admin(0, "ZZTEST Admin", "zzadmin@example.com"), email2, "secret456");
            check("   Admin reset unlocks the account", userDAO.login(email2, "secret456").getId() == u2.getId());

            // Change my password
            check("   Change password refused with wrong current password",
                    throwsApp(() -> userDAO.changePassword(u2, "not-mine", "brandnew1")));
            check("   Change password refused when new = current",
                    throwsApp(() -> userDAO.changePassword(u2, "secret456", "secret456")));
            userDAO.changePassword(u2, "secret456", "brandnew1");
            check("   Change password works", userDAO.login(email2, "brandnew1").getId() == u2.getId());
            userDAO.changePassword(u2, "brandnew1", "secret456");

            // 4. Admin adds a movie
            Movie m = new Movie(0, "ZZTEST Movie", "Drama", "English", 2024, "Test Director", "Temporary test movie");
            int movieId = movieDAO.addMovie(m);
            check("4. Add a movie", movieId > 0);
            check("   Duplicate movie rejected", throwsApp(() ->
                    movieDAO.addMovie(new Movie(0, "ZZTEST Movie", "Drama", "English", 2024, null, null))));

            // 5-8. Browse, search, filters
            check("5. Browse all movies (sample data present)", movieDAO.getAll().size() >= 1);
            check("6. Search by title", movieDAO.searchByTitle("zztest mov").size() == 1);
            check("7. Filter by genre", containsTitle(movieDAO.filterByGenre("Drama"), "ZZTEST Movie"));
            check("8. Filter by language", containsTitle(movieDAO.filterByLanguage("English"), "ZZTEST Movie"));
            check("   Filter by year", containsTitle(movieDAO.filterByYear(2024), "ZZTEST Movie"));

            // 16. No reviews yet -> no fabricated rating
            Movie fresh = movieDAO.getById(movieId);
            check("16. Movie with no reviews has null average and 0 count",
                    fresh.getAvgRating() == null && fresh.getReviewCount() == 0
                            && fresh.getRatingText().equals("No ratings yet"));
            check("    Unreviewed movie is NOT in top-rated", !containsTitle(movieDAO.getTopRated(1, 100), "ZZTEST Movie"));

            // 9. Submit a review, 10. duplicate
            Review r1 = new Review(0, u1.getId(), movieId, 9, "Excellent screenplay");
            check("9. Submit a review", reviewDAO.addReview(r1) > 0);
            check("10. Duplicate review prevented", throwsDuplicate(() ->
                    reviewDAO.addReview(new Review(0, u1.getId(), movieId, 5, "again"))));
            check("    Rating 11 rejected", throwsIllegal(() -> new Review(0, u1.getId(), movieId, 11, "x")));
            check("    Rating 0 rejected", throwsIllegal(() -> new Review(0, u1.getId(), movieId, 0, "x")));
            check("    Review for missing movie rejected", throwsApp(() ->
                    reviewDAO.addReview(new Review(0, u1.getId(), 999999, 5, "x"))));

            // 14. Averages
            reviewDAO.addReview(new Review(0, u2.getId(), movieId, 6, "Okay"));
            Movie rated = movieDAO.getById(movieId);
            check("14. Average rating = 7.5 and count = 2",
                    rated.getAvgRating() != null && Math.abs(rated.getAvgRating() - 7.5) < 0.001
                            && rated.getReviewCount() == 2);

            // 15. Top rated
            check("15. Rated movie appears in top-rated list", containsTitle(movieDAO.getTopRated(1, 100), "ZZTEST Movie"));
            check("    Threshold of 3 reviews excludes it", !containsTitle(movieDAO.getTopRated(3, 100), "ZZTEST Movie"));
            check("    Most-reviewed list includes it", containsTitle(movieDAO.getMostReviewed(100), "ZZTEST Movie"));

            // 11. Update own review
            reviewDAO.updateReview(r1.getReviewId(), 8, "Changed my mind", u1);
            Review after = reviewDAO.getById(r1.getReviewId());
            check("11. Update an existing review", after.getRating() == 8.0 && "Changed my mind".equals(after.getReviewText()));

            // 13. Permissions
            check("13. User cannot delete another user's review", throwsApp(() -> reviewDAO.deleteReview(r1.getReviewId(), u2)));
            check("    User cannot edit another user's review", throwsApp(() -> reviewDAO.updateReview(r1.getReviewId(), 1, "hacked", u2)));
            check("    Non-admin refused movie management", !u1.canManageMovies());

            // Movie with reviews cannot be deleted (ON DELETE RESTRICT)
            check("    Movie with reviews cannot be deleted", throwsApp(() -> movieDAO.deleteMovie(movieId)));

            // 12. Delete own review
            reviewDAO.deleteReview(r1.getReviewId(), u1);
            check("12. Delete a user's own review", reviewDAO.findByUserAndMovie(u1.getId(), movieId) == null);

            // Admin may delete any review
            Admin admin = new Admin(0, "ZZTEST Admin", "zzadmin@example.com");
            Review u2Review = reviewDAO.findByUserAndMovie(u2.getId(), movieId);
            reviewDAO.deleteReview(u2Review.getReviewId(), admin);
            check("    Admin can delete any review", reviewDAO.findByUserAndMovie(u2.getId(), movieId) == null);

            // Invalid IDs
            check("    Nonexistent movie ID reported", throwsApp(() -> movieDAO.getById(999999)));
            check("    Nonexistent user ID reported", throwsApp(() -> userDAO.getById(999999)));

            // Reports run without error
            check("    Rating report and genre stats run", !movieDAO.getRatingReport().isEmpty() && !movieDAO.getGenreStats().isEmpty());
            check("    User list with review counts runs", !userDAO.getAllUsersWithReviewCount().isEmpty());

            // Movie without reviews can now be deleted
            movieDAO.deleteMovie(movieId);
            check("    Movie without reviews can be deleted", throwsApp(() -> movieDAO.getById(movieId)));

            // Genre report splits multi-genre movies ("A, B" counts under A and under B)
            int comboId = movieDAO.addMovie(new Movie(0, "ZZTEST Combo", "ZZGenreA, ZZGenreB", "English", 2024, null, null));
            reviewDAO.addReview(new Review(0, u1.getId(), comboId, 8, "fine"));
            List<String[]> genres = movieDAO.getGenreStats();
            check("    Genre report lists each genre separately",
                    hasGenre(genres, "ZZGenreA") && hasGenre(genres, "ZZGenreB") && !hasGenre(genres, "ZZGenreA, ZZGenreB"));

            // Delete a movie together with its reviews (one transaction)
            check("    Movie + its reviews deleted together", movieDAO.deleteMovieWithReviews(comboId) == 1
                    && throwsApp(() -> movieDAO.getById(comboId))
                    && reviewDAO.getReviewsByUser(u1.getId()).isEmpty());
        } catch (Exception e) {
            failed++;
            System.out.println("  FAIL  unexpected exception: " + e);
            e.printStackTrace(System.out);
        } finally {
            cleanup();
        }

        System.out.println("\nResult: " + passed + " passed, " + failed + " failed.");
        System.exit(failed == 0 ? 0 : 1);
    }

    // ------------------------------------------------------------------ helpers

    private static boolean hasGenre(List<String[]> rows, String genre) {
        for (String[] r : rows) {
            if (r[0].equalsIgnoreCase(genre)) {
                return true;
            }
        }
        return false;
    }

    private interface Action { void run() throws Exception; }

    private static boolean throwsApp(Action a) {
        try { a.run(); return false; } catch (AppException e) { return true; } catch (Exception e) { return false; }
    }

    private static boolean throwsDuplicate(Action a) {
        try { a.run(); return false; } catch (ReviewDAO.DuplicateReviewException e) { return true; } catch (Exception e) { return false; }
    }

    private static boolean throwsIllegal(Action a) {
        try { a.run(); return false; } catch (IllegalArgumentException e) { return true; } catch (Exception e) { return false; }
    }

    private static boolean containsTitle(List<Movie> list, String title) {
        return list.stream().anyMatch(m -> m.getTitle().equals(title));
    }

    private static boolean storedHashLooksHashed(String email) throws Exception {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT password_hash FROM users WHERE email = ?")) {
            ps.setString(1, email);
            try (var rs = ps.executeQuery()) {
                return rs.next() && rs.getString(1).matches("\\d+:.+:.+") && !rs.getString(1).contains("secret123");
            }
        }
    }

    private static void check(String name, boolean ok) {
        if (ok) { passed++; } else { failed++; }
        System.out.println((ok ? "  PASS  " : "  FAIL  ") + name);
    }

    /** Removes only the rows this test created. */
    private static void cleanup() {
        try (Connection con = DBConnection.getConnection()) {
            run(con, "DELETE r FROM reviews r JOIN users u ON u.user_id = r.user_id WHERE u.name LIKE 'ZZTEST%'");
            run(con, "DELETE r FROM reviews r JOIN movies m ON m.movie_id = r.movie_id WHERE m.title LIKE 'ZZTEST%'");
            run(con, "DELETE FROM users WHERE name LIKE 'ZZTEST%'");
            run(con, "DELETE FROM movies WHERE title LIKE 'ZZTEST%'");
        } catch (Exception e) {
            System.out.println("  (cleanup problem: " + e.getMessage() + ")");
        }
    }

    private static void run(Connection con, String sql) throws Exception {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.executeUpdate();
        }
    }
}
