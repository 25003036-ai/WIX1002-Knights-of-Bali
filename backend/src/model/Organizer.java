// TEMP STUB (Member 1 will replace)
package model;

public class Organizer extends User {
    public Organizer(String userId, String name, int points) {
        super(userId, name, points);
    }

    @Override
    public String getRole() {
        return "ORGANIZER";
    }

    @Override
    public int getBonusPoints(String action) {
        if ("HOST_EVENT".equals(action)) {
            return 50;
        }
        return 0;
    }

    public boolean canCreateEvent() {
        return true;
    }
}
