/** An administrator. Manages movies and may manage every review. */
public class Admin extends Account {

    public Admin(int id, String name, String email) {
        super(id, name, email);
    }

    @Override
    public String getRole() { return "ADMIN"; }

    @Override
    public String getDashboardTitle() { return "ADMIN DASHBOARD"; }

    @Override
    public String[] getMenuOptions() {
        return new String[] {
            "Add Movie", "View All Movies", "Search Movie", "Update Movie Details",
            "Delete Movie", "View Registered Users", "View All Reviews",
            "View Movie Rating Reports", "View Top-Rated Movies",
            "Reset a User's Password", "Change My Password", "Logout"
        };
    }

    /** Polymorphism: same method as User, different rule - admins may manage ANY review. */
    @Override
    public boolean canManageReview(Review review) {
        return review != null;
    }

    /** Overrides the default (false) from Account. */
    @Override
    public boolean canManageMovies() {
        return true;
    }
}
