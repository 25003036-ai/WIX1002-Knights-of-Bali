// TEMP STUB (Member 1 will replace)
package model;

public class TouristVolunteer extends User {
    public TouristVolunteer(String userId, String name, int points) {
        super(userId, name, points);
    }

    @Override
    public String getRole() {
        return "TOURIST";
    }

    @Override
    public int getBonusPoints(String action) {
        if ("JOIN_EVENT".equals(action)) {
            return 20;
        }
        return 0;
    }
}
