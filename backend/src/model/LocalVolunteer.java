// TEMP STUB (Member 1 will replace)
package model;

public class LocalVolunteer extends User {
    public LocalVolunteer(String userId, String name, int points) {
        super(userId, name, points);
    }

    @Override
    public String getRole() {
        return "LOCAL";
    }

    @Override
    public int getBonusPoints(String action) {
        if ("REPORT_VERIFIED".equals(action)) {
            return 15;
        }
        return 0;
    }
}
