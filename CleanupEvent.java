// ==================== 9. CleanupEvent.java ====================
// Written by Member 1 (Data Model Architect).
// A group cleanup event (e.g. "Beach cleanup at Kuta"). Participants
// are stored in a PLAIN fixed-size array with a separate counter,
// exactly as taught in WIX1002 Ch.5 (no ArrayList allowed).
public class CleanupEvent {
    // Basic event information.
    private String eventId;        // unique ID, e.g. "E001"
    private String title;          // e.g. "Kuta Beach Cleanup"
    private String category;       // e.g. "Beach"
    private String date;           // e.g. "2026-12-04"
    private int maxCapacity;       // maximum number of participants
    // Plain array + counter (Ch.5): the array is created at full size,
    // participantCount records how many slots are actually used.
    private String[] participantIds;
    private int participantCount;

    // Constructor sets the event info and creates an EMPTY
    // participant array sized to the maximum capacity.
    public CleanupEvent(String eventId, String title, String category, String date, int maxCapacity) {
        this.eventId = eventId;
        this.title = title;
        this.category = category;
        this.date = date;
        this.maxCapacity = maxCapacity;
        this.participantIds = new String[maxCapacity];  // fixed-size plain array
        this.participantCount = 0;                      // nobody has joined yet
    }

    // ---- Getters for the event fields ----
    public String getEventId() { return eventId; }
    public String getTitle() { return title; }
    public String getCategory() { return category; }
    public String getDate() { return date; }
    public int getMaxCapacity() { return maxCapacity; }
    public int getParticipantCount() { return participantCount; }

    // Loops through only the USED part of the array and checks
    // (case-insensitively) whether this user already joined.
    public boolean hasParticipant(String userId) {
        for (int i = 0; i < participantCount; i++) {      // standard for loop (Ch.5)
            if (participantIds[i].equalsIgnoreCase(userId)) {
                return true;   // found the user in the list
            }
        }
        return false;          // finished the loop without finding them
    }

    // The event is full when used slots reach the capacity.
    public boolean isFull() {
        return participantCount >= maxCapacity;
    }

    // Adds a participant ONLY if there is space and no duplicate.
    // Silently does nothing otherwise (Member 2 checks those rules
    // first and throws the proper exceptions before calling this).
    public void addParticipant(String userId) {
        if (!isFull() && !hasParticipant(userId)) {
            participantIds[participantCount] = userId;  // place user in next free slot
            participantCount++;                          // one more slot now used
        }
    }

    // Joins all participant IDs into one comma-separated string
    // using plain string concatenation "+" (Ch.2). Returns "NONE"
    // when the event has no participants yet, so the saved line
    // always has 7 fields.
    public String getParticipantsCsv() {
        if (participantCount == 0) {
            return "NONE";
        }
        String joined = "";
        for (int i = 0; i < participantCount; i++) {
            joined = joined + participantIds[i];       // append the current id
            if (i < participantCount - 1) {            // not the last one?
                joined = joined + ",";                 // append a comma after it
            }
        }
        return joined;
    }

    // One pipe-separated line for events.txt.
    public String toFileString() {
        return eventId + "|" + title + "|" + category + "|" + date + "|"
                + maxCapacity + "|" + participantCount + "|" + getParticipantsCsv();
    }
}
