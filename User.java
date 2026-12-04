// ==================== 1. User.java ====================
// Written by Member 1 (Data Model Architect).
// User is the ABSTRACT parent class for all four user roles:
// LocalVolunteer, TouristVolunteer, Organizer and GovEmployee.
// It stores the shared data (id, name, points, level) and shared behaviour
// (addPoints, getBadgeName, toFileString) that every user inherits.
public abstract class User {
    // Encapsulated fields (WIX1002 Ch.8): private so outsiders
    // must go through getters/methods instead of touching the data directly.
    private String userId;   // unique ID, e.g. "U001"
    private String name;     // display name of the user
    private int points;      // eco points earned by doing good actions
    private int level;       // level = (points / 100) + 1, auto-recalculated

    // Parameterised constructor with the "this" keyword (WIX1002 Ch.8).
    // Level is derived immediately from the starting points.
    public User(String userId, String name, int points) {
        this.userId = userId;             // "this.userId" = the field, "userId" = the parameter
        this.name = name;
        this.points = points;
        this.level = (points / 100) + 1;  // integer division: 250 points -> level 3
    }

    // ---- Getters: read-only access to the private fields ----
    public String getUserId() { return userId; }
    public String getName() { return name; }
    public int getPoints() { return points; }
    public int getLevel() { return level; }

    // Adds eco points and automatically refreshes the level.
    public void addPoints(int pts) {
        this.points += pts;               // e.g. 120 + 50 = 170
        this.level = (this.points / 100) + 1;  // 170 points -> level 2
    }

    // Returns a badge title depending on the total points.
    public String getBadgeName() {
        if (points >= 300) {
            return "Knight of Bali";      // highest badge
        } else if (points >= 150) {
            return "Beach Guardian";      // middle badge
        } else {
            return "Bali Scout";          // starter badge
        }
    }

    // Permission checks. Default is "no" for ordinary users;
    // Organizer / GovEmployee override these in their subclasses.
    public boolean canCreateEvent() { return false; }
    public boolean canVerifyCleanup() { return false; }

    // Abstract methods (must be implemented by each subclass).
    // Each user role returns its own role code and its own bonus rule.
    public abstract String getRole();
    public abstract int calculateBonusPoints(String action);

    // Serialises this user into one pipe-separated line for users.txt.
    // The role code is written first so Member 2 knows which subclass
    // to rebuild when reading the file back.
    public String toFileString() {
        return getRole() + "|" + userId + "|" + name + "|" + points + "|" + level;
    }
}
