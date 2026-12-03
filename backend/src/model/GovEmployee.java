// TEMP STUB (Member 1 will replace)
package model;

public class GovEmployee extends User {
    public GovEmployee(String userId, String name, int points) {
        super(userId, name, points);
    }

    @Override
    public String getRole() {
        return "GOV";
    }

    @Override
    public int getBonusPoints(String action) {
        if ("VERIFY_CLEANUP".equals(action)) {
            return 30;
        }
        return 0;
    }

    public boolean canVerifyCleanup() {
        return true;
    }
}
