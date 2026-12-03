// TEMP STUB (Member 1 will replace)
package model;

public abstract class User {
    private String userId;
    private String name;
    private int points;
    private int level;

    protected User(String userId, String name, int points) {
        this.userId = userId;
        this.name = name;
        this.points = points;
        this.level = (points / 100) + 1;
    }

    public abstract String getRole();

    // Returns this role's bonus for the given action keyword, or 0 when the
    // action does not belong to this role (prevents wrong-role bonuses).
    public abstract int getBonusPoints(String action);

    public void addPoints(int pts) {
        this.points += pts;
        this.level = (this.points / 100) + 1;
    }

    public String getBadgeName() {
        if (points >= 300) {
            return "Knight of Bali";
        }
        if (points >= 150) {
            return "Beach Guardian";
        }
        return "Bali Scout";
    }

    public String getUserId() { return userId; }
    public String getName() { return name; }
    public int getPoints() { return points; }
    public int getLevel() { return level; }
}
