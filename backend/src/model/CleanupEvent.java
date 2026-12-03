// TEMP STUB (Member 1 will replace)
package model;

public class CleanupEvent {
    private String eventId;
    private String title;
    private String category;
    private String date;
    private int maxCap;
    private String[] participantIds;
    private int participantCount;

    public CleanupEvent(String eventId, String title, String category, String date, int maxCap) {
        this.eventId = eventId;
        this.title = title;
        this.category = category;
        this.date = date;
        this.maxCap = maxCap < 1 ? 1 : maxCap;
        // participant array is sized to maxCap so it can never overflow
        this.participantIds = new String[this.maxCap];
        this.participantCount = 0;
    }

    public boolean isFull() {
        return participantCount >= maxCap;
    }

    public boolean hasParticipant(String userId) {
        for (int i = 0; i < participantCount; i++) {
            if (participantIds[i].equals(userId)) {
                return true;
            }
        }
        return false;
    }

    public void addParticipant(String userId) {
        if (participantCount < participantIds.length && !hasParticipant(userId)) {
            participantIds[participantCount] = userId;
            participantCount++;
        }
    }

    // Rebuilds the participant array from a comma-separated save-file value.
    public void loadParticipants(String csv) {
        this.participantIds = new String[this.maxCap];
        this.participantCount = 0;
        if (csv == null || csv.isEmpty()) {
            return;
        }
        int start = 0;
        for (int i = 0; i <= csv.length(); i++) {
            if (i == csv.length() || csv.charAt(i) == ',') {
                String id = csv.substring(start, i).trim();
                if (!id.isEmpty() && participantCount < participantIds.length) {
                    participantIds[participantCount] = id;
                    participantCount++;
                }
                start = i + 1;
            }
        }
    }

    public String getParticipantListText() {
        String result = "";
        for (int i = 0; i < participantCount; i++) {
            if (i > 0) {
                result += ",";
            }
            result += participantIds[i];
        }
        return result;
    }

    public String getEventId() { return eventId; }
    public String getTitle() { return title; }
    public String getCategory() { return category; }
    public String getDate() { return date; }
    public int getMaxCap() { return maxCap; }
    public int getParticipantCount() { return participantCount; }
}
