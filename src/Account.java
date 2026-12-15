import java.util.regex.Pattern;

/**
 * ABSTRACTION + INHERITANCE: the common part of every person who can log in.
 * It cannot be instantiated; only User and Admin can.
 * The abstract methods are implemented differently by each subclass,
 * which is how we get POLYMORPHISM (see User and Admin).
 */
public abstract class Account {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    // ENCAPSULATION: fields are private, reached only through getters/setters.
    private int id;
    private String name;
    private String email;

    protected Account(int id, String name, String email) {
        this.id = id;
        setName(name);     // constructors reuse the validating setters
        setEmail(email);
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getName() { return name; }

    public final void setName(String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Name cannot be empty.");
        }
        if (name.trim().length() > 100) {
            throw new IllegalArgumentException("Name must be at most 100 characters.");
        }
        this.name = name.trim();
    }

    public String getEmail() { return email; }

    public final void setEmail(String email) {
        if (!isValidEmail(email)) {
            throw new IllegalArgumentException("Invalid email address (example: rahul@example.com).");
        }
        this.email = email.trim().toLowerCase();
    }

    public static boolean isValidEmail(String email) {
        return email != null && email.trim().length() <= 100
                && EMAIL_PATTERN.matcher(email.trim()).matches();
    }

    // ---- behaviour that differs between User and Admin (polymorphism) ----

    /** "USER" or "ADMIN" - stored in the users.role column. */
    public abstract String getRole();

    /** Heading printed above the dashboard menu. */
    public abstract String getDashboardTitle();

    /** The numbered menu entries shown after login. */
    public abstract String[] getMenuOptions();

    /** May this account edit/delete the given review? */
    public abstract boolean canManageReview(Review review);

    /** May this account add, update or delete movies? */
    public boolean canManageMovies() {
        return false;     // default; Admin overrides it
    }

    public boolean isAdmin() {
        return "ADMIN".equals(getRole());
    }
}
