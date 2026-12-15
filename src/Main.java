import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.function.Consumer;

/**
 * Entry point and terminal user interface.
 * Main only talks to the user and calls the DAO classes; it contains no SQL.
 */
public class Main {

    private static final String LINE = "============================================";
    private static final String THIN = "--------------------------------------------";
    private static final int MIN_REVIEWS_DEFAULT = 1;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final UserDAO userDAO = new UserDAO();
    private static final MovieDAO movieDAO = new MovieDAO();
    private static final ReviewDAO reviewDAO = new ReviewDAO();

    public static void main(String[] args) {
        try {
            DBConnection.testConnection();               // fail early with a helpful message
            System.out.println("[OK] Connected to MySQL.");
            userDAO.ensureSchemaUpdates();               // adds newer columns to an older database
            ensureAdminExists();
            runMainMenu();
        } catch (AppException e) {
            System.out.println("\n[ERROR] " + e.getMessage());
        } catch (SQLException e) {
            System.out.println("\n[ERROR] Database problem: " + e.getMessage());
        } catch (NoSuchElementException e) {
            System.out.println("\nInput closed. Goodbye!");
        } catch (RuntimeException e) {
            System.out.println("\n[ERROR] Unexpected problem: " + e);
        }
    }

    // ================================================================ MAIN MENU

    private static void runMainMenu() {
        while (true) {
            System.out.println("\n" + LINE);
            System.out.println("   MOVIE REVIEW AND RATING PLATFORM");
            System.out.println(LINE);
            System.out.println(" 1. Register User");
            System.out.println(" 2. User Login");
            System.out.println(" 3. Forgot Password");
            System.out.println(" 4. Admin Login");
            System.out.println(" 5. Browse All Movies");
            System.out.println(" 6. Search Movies");
            System.out.println(" 7. Filter Movies by Genre");
            System.out.println(" 8. Filter Movies by Language");
            System.out.println(" 9. View Top-Rated Movies");
            System.out.println("10. View Most-Reviewed Movies");
            System.out.println("11. Exit");
            System.out.println(THIN);
            int choice = InputHelper.readInt("Enter choice: ");

            try {
                switch (choice) {
                    case 1 -> registerUser();
                    case 2 -> login(false);
                    case 3 -> forgotPassword();
                    case 4 -> login(true);
                    case 5 -> showMovies(movieDAO.getAll(), "ALL MOVIES");
                    case 6 -> searchMovies();
                    case 7 -> filterByGenre();
                    case 8 -> filterByLanguage();
                    case 9 -> showTopRated();
                    case 10 -> showMostReviewed();
                    case 11 -> {
                        System.out.println("Thank you for using the platform. Goodbye!");
                        return;
                    }
                    default -> error("Invalid choice. Please enter a number from 1 to 11.");
                }
            } catch (AppException | IllegalArgumentException e) {
                error(e.getMessage());
            } catch (SQLException e) {
                error("Database problem: " + e.getMessage());
            } catch (NoSuchElementException e) {
                throw e;                                  // input closed: let main() say goodbye
            } catch (RuntimeException e) {
                error("Unexpected problem: " + e);        // never crash back to the terminal
            }
        }
    }

    // ============================================================ ACCOUNT FLOW

    /** First run: there must be at least one administrator, so offer to create it. */
    private static void ensureAdminExists() throws SQLException, AppException {
        if (userDAO.adminExists()) {
            return;
        }
        System.out.println("\n" + LINE);
        System.out.println("   FIRST-TIME SETUP: create the administrator");
        System.out.println(LINE);
        while (true) {
            try {
                String name = InputHelper.readRequired("Admin name     : ");
                String email = readValidEmail("Admin email    : ");
                String password = readNewPassword("Admin password (min 6 characters)");
                userDAO.createAdmin(name, email, password);
                success("Administrator account created.");
                return;
            } catch (AppException e) {
                error(e.getMessage());
            }
        }
    }

    private static void registerUser() throws SQLException, AppException {
        heading("REGISTER");
        String name = InputHelper.readRequired("Name     : ");
        String email = readValidEmail("Email    : ");
        if (userDAO.emailExists(email)) {
            throw new AppException("An account with this email already exists. Use 'User Login' or 'Forgot Password'.");
        }
        String password = readNewPassword("Password (min 6 characters)");
        System.out.println("Pick a security question. You will need its answer if you forget your password.");
        String question = chooseSecurityQuestion();
        String answer = InputHelper.readRequired("Answer   : ");
        User user = userDAO.register(name, email, password);
        userDAO.setSecurityQuestion(user.getId(), question, answer);
        success("Registration successful. Your user ID is " + user.getId() + ". You can now log in.");
    }

    /** Shows the list of security questions and returns the one the user picks. */
    private static String chooseSecurityQuestion() {
        String[] questions = UserDAO.SECURITY_QUESTIONS;
        for (int i = 0; i < questions.length; i++) {
            System.out.printf(" %d. %s%n", i + 1, questions[i]);
        }
        while (true) {
            int pick = InputHelper.readInt("Question number: ");
            if (pick >= 1 && pick <= questions.length) {
                return questions[pick - 1];
            }
            error("Please enter a number from 1 to " + questions.length + ".");
        }
    }

    /** Forgot Password: email -> security question -> answer (3 tries) -> new password. */
    private static void forgotPassword() throws SQLException, AppException {
        heading("FORGOT PASSWORD");
        String email = InputHelper.readRequired("Email    : ");
        String question = userDAO.getSecurityQuestion(email);
        System.out.println("Security question: " + question);

        final int maxTries = 3;
        String answer = null;
        for (int attempt = 1; attempt <= maxTries; attempt++) {
            String tryAnswer = InputHelper.readRequired("Answer   : ");
            if (userDAO.checkSecurityAnswer(email, tryAnswer)) {
                answer = tryAnswer;
                break;
            }
            error("Incorrect answer. " + (maxTries - attempt) + " attempt(s) left.");
        }
        if (answer == null) {
            throw new AppException("Too many incorrect answers. Ask the administrator to reset your password.");
        }

        String newPassword = readNewPassword("New password (min 6 characters)");
        userDAO.resetPasswordWithAnswer(email, answer, newPassword);
        success("Password changed. You can now log in with your new password.");
    }

    /**
     * Asks for a new password twice so a typo does not lock the user out.
     * Only the password is asked again on a mismatch, not the whole form.
     */
    private static String readNewPassword(String label) {
        while (true) {
            String first = InputHelper.readPassword(label + ": ");
            if (first.length() < 6) {
                error("Password must be at least 6 characters.");
                continue;
            }
            String second = InputHelper.readPassword("Type it again to confirm: ");
            if (first.equals(second)) {
                return first;
            }
            error("The two passwords do not match. Please try again.");
        }
    }

    /** Keeps asking until the text looks like an email address. */
    private static String readValidEmail(String prompt) {
        while (true) {
            String email = InputHelper.readRequired(prompt);
            if (Account.isValidEmail(email)) {
                return email.trim().toLowerCase();
            }
            error("Invalid email address (example: rahul@example.com).");
        }
    }

    /** Both roles: change your own password (the current one is required). */
    private static void changeMyPassword(Account account) throws SQLException, AppException {
        heading("CHANGE MY PASSWORD");
        String current = InputHelper.readPassword("Current password: ");
        String newPassword = readNewPassword("New password (min 6 characters)");
        userDAO.changePassword(account, current, newPassword);
        success("Password changed. Use the new password next time you log in.");
    }

    /** User dashboard: add or change the security question used by Forgot Password. */
    private static void setSecurityQuestion(Account user) throws SQLException, AppException {
        heading("SET SECURITY QUESTION");
        String question = chooseSecurityQuestion();
        String answer = InputHelper.readRequired("Answer   : ");
        userDAO.setSecurityQuestion(user.getId(), question, answer);
        success("Security question saved. You can now use 'Forgot Password' on the main menu.");
    }

    /** Admin dashboard: reset the password of a user who cannot use Forgot Password. */
    private static void resetUserPassword(Account admin) throws SQLException, AppException {
        heading("RESET A USER'S PASSWORD");
        String email = InputHelper.readRequired("User email : ");
        String newPassword = readNewPassword("New password (min 6 characters)");
        userDAO.adminResetPassword(admin, email, newPassword);
        success("Password reset for " + email.trim().toLowerCase() + ". Tell the user their new password.");
    }

    /** Shared by "User Login" and "Admin Login"; adminOnly decides which kind is accepted. */
    private static void login(boolean adminOnly) throws SQLException, AppException {
        heading(adminOnly ? "ADMIN LOGIN" : "USER LOGIN");
        String email = InputHelper.readRequired("Email    : ");
        String password = InputHelper.readPassword("Password : ");
        Account account = userDAO.login(email, password);

        if (account.isAdmin() != adminOnly) {
            throw new AppException(adminOnly
                    ? "This account is not an administrator."
                    : "This is an administrator account. Please use 'Admin Login'.");
        }
        success("Welcome, " + account.getName() + "!");
        runDashboard(account);
    }

    // ============================================================== DASHBOARD

    /**
     * One loop for both roles. The title and menu text come from the Account
     * object itself (polymorphism); only the actions differ by role.
     */
    private static void runDashboard(Account account) {
        while (true) {
            System.out.println("\n============= " + account.getDashboardTitle() + " =============");
            String[] options = account.getMenuOptions();
            for (int i = 0; i < options.length; i++) {
                System.out.printf("%2d. %s%n", i + 1, options[i]);
            }
            System.out.println(THIN);
            int choice = InputHelper.readInt("Enter choice: ");
            if (choice < 1 || choice > options.length) {
                error("Invalid choice. Please enter a number from 1 to " + options.length + ".");
                continue;
            }
            if (choice == options.length) {          // last entry is always Logout
                success("Logged out.");
                return;
            }
            try {
                if (account.isAdmin()) {
                    adminAction(choice, account);
                } else {
                    userAction(choice, account);
                }
            } catch (AppException | IllegalArgumentException e) {
                error(e.getMessage());
            } catch (SQLException e) {
                error("Database problem: " + e.getMessage());
            } catch (NoSuchElementException e) {
                throw e;
            } catch (RuntimeException e) {
                error("Unexpected problem: " + e);
            }
        }
    }

    private static void userAction(int choice, Account user) throws SQLException, AppException {
        switch (choice) {
            case 1 -> showMovies(movieDAO.getAll(), "ALL MOVIES");
            case 2 -> searchMovies();
            case 3 -> viewMovieDetails();
            case 4 -> addReview(user);
            case 5 -> viewReviewsForMovie();
            case 6 -> updateMyReview(user);
            case 7 -> deleteReview(user, true);
            case 8 -> showReviews(reviewDAO.getReviewsByUser(user.getId()), "MY REVIEW HISTORY", true, false);
            case 9 -> showTopRated();
            case 10 -> changeMyPassword(user);
            case 11 -> setSecurityQuestion(user);
            default -> { }
        }
    }

    private static void adminAction(int choice, Account admin) throws SQLException, AppException {
        switch (choice) {
            case 1 -> addMovie(admin);
            case 2 -> showMovies(movieDAO.getAll(), "ALL MOVIES");
            case 3 -> searchMovies();
            case 4 -> updateMovie(admin);
            case 5 -> deleteMovie(admin);
            case 6 -> viewUsers();
            case 7 -> viewAllReviews(admin);
            case 8 -> viewReports();
            case 9 -> showTopRated();
            case 10 -> resetUserPassword(admin);
            case 11 -> changeMyPassword(admin);
            default -> { }
        }
    }

    // ============================================================ MOVIE VIEWS

    private static void searchMovies() throws SQLException, AppException {
        heading("SEARCH MOVIES");
        System.out.println("1. By title\n2. By release year\n3. By genre\n4. By language");
        int how = InputHelper.readInt("Search by: ");
        switch (how) {
            case 1 -> showMovies(movieDAO.searchByTitle(InputHelper.readLine("Title contains: ")), "SEARCH RESULTS");
            case 2 -> showMovies(movieDAO.filterByYear(InputHelper.readInt("Release year: ")), "MOVIES BY YEAR");
            case 3 -> filterByGenre();
            case 4 -> filterByLanguage();
            default -> error("Invalid choice.");
        }
    }

    private static void filterByGenre() throws SQLException, AppException {
        heading("FILTER BY GENRE");
        System.out.println("Available genres: " + String.join(", ", uniqueGenres()));
        showMovies(movieDAO.filterByGenre(InputHelper.readLine("Genre: ")), "MOVIES BY GENRE");
    }

    /**
     * A film can have several genres stored as one text ("Crime, Drama"). This splits those texts into
     * single genres and removes repeats, so each genre is listed exactly once, in alphabetical order.
     */
    private static List<String> uniqueGenres() throws SQLException, AppException {
        java.util.TreeSet<String> genres = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (String stored : movieDAO.getDistinctValues("genre")) {
            for (String part : stored.split(",")) {
                if (!part.isBlank()) {
                    genres.add(part.trim());
                }
            }
        }
        return new java.util.ArrayList<>(genres);
    }

    private static void filterByLanguage() throws SQLException, AppException {
        heading("FILTER BY LANGUAGE");
        System.out.println("Available languages: " + String.join(", ", movieDAO.getDistinctValues("language")));
        showMovies(movieDAO.filterByLanguage(InputHelper.readLine("Language: ")), "MOVIES BY LANGUAGE");
    }

    private static void showTopRated() throws SQLException, AppException {
        heading("TOP-RATED MOVIES");
        System.out.println("Ranked by a weighted score, so a film needs several good reviews to reach the top");
        System.out.println("(one 10/10 vote is not enough). Unreviewed movies get no rating.");
        int min = InputHelper.readIntOrDefault(
                "Minimum number of reviews [" + MIN_REVIEWS_DEFAULT + "]: ", MIN_REVIEWS_DEFAULT);
        showMovies(movieDAO.getTopRated(min, 10), "TOP-RATED MOVIES (min " + Math.max(1, min) + " review(s))");
    }

    private static void showMostReviewed() throws SQLException, AppException {
        showMovies(movieDAO.getMostReviewed(10), "MOST-REVIEWED MOVIES");
    }

    private static void viewMovieDetails() throws SQLException, AppException {
        Movie m = movieDAO.getById(InputHelper.readInt("Movie ID: "));
        System.out.println("\n" + THIN);
        System.out.println("Title    : " + m.getTitle() + " (" + m.getReleaseYear() + ")");
        System.out.println("Genre    : " + m.getGenre());
        System.out.println("Language : " + m.getLanguage());
        System.out.println("Director : " + (m.getDirector() == null ? "-" : m.getDirector()));
        System.out.println("Rating   : " + m.getRatingText() + "  (" + m.getReviewCount() + " review(s))");
        System.out.println("About    : " + (m.getDescription() == null ? "-" : m.getDescription()));
        System.out.println(THIN);
        showReviews(reviewDAO.getReviewsForMovie(m.getMovieId()), "REVIEWS", false, true);
    }

    private static void viewReviewsForMovie() throws SQLException, AppException {
        Movie m = movieDAO.getById(InputHelper.readInt("Movie ID: "));
        showReviews(reviewDAO.getReviewsForMovie(m.getMovieId()),
                "REVIEWS FOR " + m.getTitle().toUpperCase() + " (" + m.getRatingText() + ")", false, true);
    }

    // ============================================================ USER REVIEWS

    private static void addReview(Account user) throws SQLException, AppException {
        heading("ADD RATING AND REVIEW");
        Movie m = movieDAO.getById(InputHelper.readInt("Movie ID: "));
        System.out.println("Movie: " + m.getTitle() + " (" + m.getReleaseYear() + ")");
        double rating = InputHelper.readRating("Your rating (1-10): ");
        String text = InputHelper.readLine("Your review: ");

        Review review = new Review(0, user.getId(), m.getMovieId(), rating, text);
        try {
            reviewDAO.addReview(review);
            success("Review submitted: " + m.getTitle() + " - " + review.getRating() + "/10");
        } catch (ReviewDAO.DuplicateReviewException e) {
            // One review per user per movie: offer to update the existing one instead.
            System.out.println("[!] " + e.getMessage());
            if (InputHelper.confirm("Replace your existing review with this one?")) {
                Review old = reviewDAO.findByUserAndMovie(user.getId(), m.getMovieId());
                reviewDAO.updateReview(old.getReviewId(), rating, text, user);
                success("Your review was updated.");
            }
        }
    }

    private static void updateMyReview(Account user) throws SQLException, AppException {
        heading("UPDATE MY REVIEW");
        Movie m = movieDAO.getById(InputHelper.readInt("Movie ID: "));
        Review old = reviewDAO.findByUserAndMovie(user.getId(), m.getMovieId());
        if (old == null) {
            throw new AppException("You have not reviewed '" + m.getTitle() + "' yet. Use 'Add Rating and Review'.");
        }
        System.out.println("Current rating: " + old.getRating() + "/10");
        System.out.println("Current review: " + (old.getReviewText() == null ? "-" : old.getReviewText()));
        System.out.println("(Press Enter to keep a value unchanged.)");

        double rating = old.getRating();
        while (true) {
            String s = InputHelper.readLine("New rating (1-10): ");
            if (s.isEmpty()) {
                break;
            }
            try {
                double r = Double.parseDouble(s);
                if (r >= 1 && r <= 10) {
                    rating = r;
                    break;
                }
                error("Rating must be between 1 and 10.");
            } catch (NumberFormatException e) {
                error("Please enter a number such as 8 or 7.5.");
            }
        }
        String text = InputHelper.readLine("New review text (- to remove the written review): ");
        if (text.isEmpty()) {
            text = old.getReviewText();
        } else if (text.equals("-")) {
            text = null;                                   // keep only the rating
        }
        reviewDAO.updateReview(old.getReviewId(), rating, text, user);
        success("Review updated.");
    }

    /** ownOnly = true: show only my reviews (user menu). Admin passes false to see all. */
    private static void deleteReview(Account actor, boolean ownOnly) throws SQLException, AppException {
        heading("DELETE REVIEW");
        if (ownOnly) {
            List<Review> mine = reviewDAO.getReviewsByUser(actor.getId());
            showReviews(mine, "MY REVIEWS", true, false);
            if (mine.isEmpty()) {
                return;
            }
        }
        int id = InputHelper.readInt("Review ID to delete: ");
        Review r = reviewDAO.getById(id);
        if (!actor.canManageReview(r)) {
            throw new AppException("You can only delete your own reviews.");
        }
        if (InputHelper.confirm("Delete the review of '" + r.getMovieTitle() + "' by " + r.getUserName() + "?")) {
            reviewDAO.deleteReview(id, actor);
            success("Review deleted.");
        } else {
            System.out.println("Cancelled.");
        }
    }

    // ================================================================== ADMIN

    private static void addMovie(Account admin) throws SQLException, AppException {
        requireMovieManager(admin);
        heading("ADD MOVIE");
        Movie m = new Movie();
        fillMovie(m);
        int id = movieDAO.addMovie(m);
        success("Movie added with ID " + id + ".");
    }

    private static void updateMovie(Account admin) throws SQLException, AppException {
        requireMovieManager(admin);
        heading("UPDATE MOVIE");
        Movie m = movieDAO.getById(InputHelper.readInt("Movie ID: "));
        System.out.println("Editing: " + m.getTitle() + "  (press Enter to keep a value)");
        fillMovie(m);
        movieDAO.updateMovie(m);
        success("Movie updated.");
    }

    private static void deleteMovie(Account admin) throws SQLException, AppException {
        requireMovieManager(admin);
        heading("DELETE MOVIE");
        Movie m = movieDAO.getById(InputHelper.readInt("Movie ID: "));
        if (m.getReviewCount() == 0) {
            if (InputHelper.confirm("Delete '" + m.getTitle() + "'?")) {
                movieDAO.deleteMovie(m.getMovieId());
                success("Movie deleted.");
            } else {
                System.out.println("Cancelled.");
            }
            return;
        }
        System.out.println("[!] '" + m.getTitle() + "' has " + m.getReviewCount()
                + " review(s). Deleting the movie also deletes ALL of them. This cannot be undone.");
        if (InputHelper.confirm("Delete the movie and its " + m.getReviewCount() + " review(s)?")) {
            int removed = movieDAO.deleteMovieWithReviews(m.getMovieId());
            success("Movie deleted together with " + removed + " review(s).");
        } else {
            System.out.println("Cancelled.");
        }
    }

    /** Role check: even if this method were reached by mistake, a non-admin is refused. */
    private static void requireMovieManager(Account account) throws AppException {
        if (!account.canManageMovies()) {
            throw new AppException("Access denied: administrator rights required.");
        }
    }

    private static void viewUsers() throws SQLException, AppException {
        List<String[]> rows = userDAO.getAllUsersWithReviewCount();
        heading("REGISTERED USERS");
        System.out.printf("%-5s %-22s %-30s %-7s %s%n", "ID", "Name", "Email", "Role", "Reviews");
        System.out.println(THIN + "-----------------------------");
        for (String[] r : rows) {
            System.out.printf("%-5s %-22s %-30s %-7s %s%n", r[0], cut(r[1], 22), cut(r[2], 30), r[3], r[4]);
        }
        int id = InputHelper.readIntOrDefault("\nEnter a user ID to see their reviews (Enter to skip): ", 0);
        if (id != 0) {
            Account u = userDAO.getById(id);               // throws if the ID does not exist
            showReviews(reviewDAO.getReviewsByUser(u.getId()), "REVIEWS BY " + u.getName().toUpperCase(), true, false);
        }
    }

    private static void viewAllReviews(Account admin) throws SQLException, AppException {
        showReviews(reviewDAO.getAllReviews(), "ALL REVIEWS", true, true);
        int id = InputHelper.readIntOrDefault("Enter a review ID to delete it (Enter to skip): ", 0);
        if (id != 0) {
            Review r = reviewDAO.getById(id);
            if (InputHelper.confirm("Delete review #" + id + " of '" + r.getMovieTitle() + "' by " + r.getUserName() + "?")) {
                reviewDAO.deleteReview(id, admin);
                success("Review deleted.");
            }
        }
    }

    private static void viewReports() throws SQLException, AppException {
        heading("MOVIE RATING REPORT");
        System.out.printf("%-5s %-30s %8s %8s %6s %6s%n", "ID", "Title", "Reviews", "Average", "Min", "Max");
        System.out.println(THIN + "-----------");
        for (String[] r : movieDAO.getRatingReport()) {
            System.out.printf("%-5s %-30s %8s %8s %6s %6s%n", r[0], cut(r[1], 30), r[2], r[3], r[4], r[5]);
        }
        heading("RATINGS BY GENRE");
        System.out.printf("%-18s %7s %8s %8s%n", "Genre", "Movies", "Reviews", "Average");
        System.out.println(THIN);
        for (String[] r : movieDAO.getGenreStats()) {
            System.out.printf("%-18s %7s %8s %8s%n", cut(r[0], 18), r[1], r[2], r[3]);
        }
        System.out.println("('-' means no reviews yet; no rating is invented.)");
    }

    // ========================================================== INPUT FORMS

    /**
     * Fills (or edits) a Movie field by field. Each setter validates its value;
     * if it throws, we show the message and ask again.
     */
    private static void fillMovie(Movie m) {
        boolean editing = m.getTitle() != null;
        askField("Title", editing ? m.getTitle() : null, true, m::setTitle);
        askField("Genre", editing ? m.getGenre() : null, true, m::setGenre);
        askField("Language", editing ? m.getLanguage() : null, true, m::setLanguage);
        askField("Release year", editing ? String.valueOf(m.getReleaseYear()) : null, true,
                s -> m.setReleaseYear(Integer.parseInt(s)));
        askField("Director", m.getDirector(), false, m::setDirector);
        askField("Description", m.getDescription(), false, m::setDescription);
    }

    private static void askField(String label, String current, boolean required, Consumer<String> setter) {
        while (true) {
            String hint = current == null ? "" : " [" + cut(current, 40) + "]"
                    + (required ? "" : " (- to clear)");
            String input = InputHelper.readLine(label + hint + ": ");
            if (!required && input.equals("-")) {
                setter.accept("");                   // optional field cleared
                return;
            }
            if (input.isEmpty()) {
                if (current != null) {
                    return;                      // keep the existing value
                }
                if (!required) {
                    setter.accept("");           // optional field left empty
                    return;
                }
                error(label + " cannot be empty.");
                continue;
            }
            try {
                setter.accept(input);
                return;
            } catch (NumberFormatException e) {
                error("Please enter a valid number.");
            } catch (IllegalArgumentException e) {
                error(e.getMessage());
            }
        }
    }

    // ============================================================== DISPLAYING

    private static void showMovies(List<Movie> movies, String title) {
        heading(title);
        if (movies.isEmpty()) {
            System.out.println("No movies found.");
            return;
        }
        System.out.printf("%-4s %-28s %-17s %-10s %-5s %-14s %s%n",
                "ID", "Title", "Genre", "Language", "Year", "Rating", "Reviews");
        System.out.println(THIN + "-------------------------------------");
        for (Movie m : movies) {
            System.out.printf("%-4d %-28s %-17s %-10s %-5d %-14s %d%n",
                    m.getMovieId(), cut(m.getTitle(), 28), cut(m.getGenre(), 17), cut(m.getLanguage(), 10),
                    m.getReleaseYear(), m.getRatingText(), m.getReviewCount());
        }
        System.out.println(movies.size() + " movie(s).");
    }

    private static void showReviews(List<Review> reviews, String title, boolean showMovie, boolean showUser) {
        heading(title);
        if (reviews.isEmpty()) {
            System.out.println("No reviews yet.");
            return;
        }
        for (Review r : reviews) {
            StringBuilder head = new StringBuilder("[Review #" + r.getReviewId() + "] ");
            if (showMovie) {
                head.append("Movie: ").append(r.getMovieTitle()).append("  ");
            }
            if (showUser) {
                head.append("User: ").append(r.getUserName()).append("  ");
            }
            head.append("Rating: ").append(r.getRating()).append("/10");
            System.out.println(head);
            System.out.println("   " + (r.getReviewText() == null ? "(no written review)" : r.getReviewText()));
            System.out.println("   Date: " + (r.getReviewDate() == null ? "-"
                    : r.getReviewDate().toLocalDateTime().format(DATE_FORMAT)));
            System.out.println();
        }
    }

    private static void heading(String text) {
        System.out.println("\n" + LINE + "\n  " + text + "\n" + LINE);
    }

    private static void success(String message) {
        System.out.println("[SUCCESS] " + message);
    }

    private static void error(String message) {
        System.out.println("[ERROR] " + message);
    }

    /** Shortens long text so table columns stay aligned. */
    private static String cut(String s, int max) {
        if (s == null) {
            return "-";
        }
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
