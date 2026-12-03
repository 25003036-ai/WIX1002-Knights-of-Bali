// TEMP STUB (Member 1 will replace)
package model;

public class TrashLog {
    private String logId;
    private String userId;
    private String eventId;
    private String trashType;
    private double weightKg;
    private int pointsEarned;

    public TrashLog(String logId, String userId, String eventId,
                    String trashType, double weightKg, int pointsEarned) {
        this.logId = logId;
        this.userId = userId;
        this.eventId = eventId;
        this.trashType = trashType;
        this.weightKg = weightKg;
        this.pointsEarned = pointsEarned;
    }

    public String getLogId() { return logId; }
    public String getUserId() { return userId; }
    public String getEventId() { return eventId; }
    public String getTrashType() { return trashType; }
    public double getWeightKg() { return weightKg; }
    public int getPointsEarned() { return pointsEarned; }
}
