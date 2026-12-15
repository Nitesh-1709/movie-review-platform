/** A normal reviewer. Can only manage reviews that belong to them. */
public class User extends Account {

    public User(int id, String name, String email) {
        super(id, name, email);
    }

    @Override
    public String getRole() { return "USER"; }

    @Override
    public String getDashboardTitle() { return "USER DASHBOARD"; }

    @Override
    public String[] getMenuOptions() {
        return new String[] {
            "Browse Movies", "Search Movies", "View Movie Details",
            "Add Rating and Review", "View Reviews for a Movie", "Update My Review",
            "Delete My Review", "View My Review History", "View Top-Rated Movies",
            "Change My Password", "Set Security Question (for Forgot Password)", "Logout"
        };
    }

    /** Polymorphism: a user may only touch their OWN review. */
    @Override
    public boolean canManageReview(Review review) {
        return review != null && review.getUserId() == getId();
    }
}
