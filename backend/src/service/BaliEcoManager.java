package service;

import exceptions.DuplicateJoinException;
import exceptions.EventFullException;
import exceptions.InvalidTrashInputException;
import exceptions.MissingEvidenceException;
import exceptions.UnauthorizedAccessException;
import model.BaliSpot;
import model.BinSpot;
import model.CleanupEvent;
import model.DirtySpot;
import model.GovEmployee;
import model.LocalVolunteer;
import model.Organizer;
import model.TouristVolunteer;
import model.TrashLog;
import model.User;
import storage.FileManager;

// Core business logic. Plain arrays + int counters only; linear search,
// left-shift delete, Bubble Sort on a copied array for the leaderboard.
// Every mutating method saves to data/*.txt immediately via FileManager.
public class BaliEcoManager {
    private static final int MAX_USERS = 100;
    private static final int MAX_SPOTS = 100;
    private static final int MAX_EVENTS = 50;
    private static final int MAX_LOGS = 200;

    private User[] users = new User[MAX_USERS];
    private int userCount = 0;
    private BaliSpot[] spots = new BaliSpot[MAX_SPOTS];
    private int spotCount = 0;
    private CleanupEvent[] events = new CleanupEvent[MAX_EVENTS];
    private int eventCount = 0;
    private TrashLog[] logs = new TrashLog[MAX_LOGS];
    private int logCount = 0;

    private FileManager fileManager;

    public BaliEcoManager(FileManager fileManager) {
        this.fileManager = fileManager;
        this.fileManager.loadAll(this);
    }

    // ---------- load hooks used by FileManager during startup reload ----------

    public void addLoadedUser(User user) {
        if (userCount < MAX_USERS) {
            users[userCount] = user;
            userCount++;
        }
    }

    public void addLoadedSpot(BaliSpot spot) {
        if (spotCount < MAX_SPOTS) {
            spots[spotCount] = spot;
            spotCount++;
        }
    }

    public void addLoadedEvent(CleanupEvent event) {
        if (eventCount < MAX_EVENTS) {
            events[eventCount] = event;
            eventCount++;
        }
    }

    public void addLoadedLog(TrashLog log) {
        if (logCount < MAX_LOGS) {
            logs[logCount] = log;
            logCount++;
        }
    }

    public int getUserCount() { return userCount; }
    public User getUserAt(int index) { return users[index]; }
    public int getSpotCount() { return spotCount; }
    public BaliSpot getSpotAt(int index) { return spots[index]; }
    public int getEventCount() { return eventCount; }
    public CleanupEvent getEventAt(int index) { return events[index]; }
    public int getLogCount() { return logCount; }
    public TrashLog getLogAt(int index) { return logs[index]; }

    // ---------- ID generation from the highest existing numeric ID ----------

    // Scans loaded records so IDs keep increasing across restarts.
    private String nextId(String prefix, String[] existingIds, int count) {
        int highest = 0;
        for (int i = 0; i < count; i++) {
            String id = existingIds[i];
            if (id != null && id.startsWith(prefix) && id.length() > prefix.length()) {
                String digits = id.substring(prefix.length());
                if (isAllDigits(digits)) {
                    int value = Integer.parseInt(digits);
                    if (value > highest) {
                        highest = value;
                    }
                }
            }
        }
        return prefix + String.format("%03d", highest + 1);
    }

    private boolean isAllDigits(String text) {
        if (text.isEmpty()) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    private String nextUserId() {
        String[] ids = new String[userCount];
        for (int i = 0; i < userCount; i++) {
            ids[i] = users[i].getUserId();
        }
        return nextId("U", ids, userCount);
    }

    private String nextSpotId() {
        String[] ids = new String[spotCount];
        for (int i = 0; i < spotCount; i++) {
            ids[i] = spots[i].getSpotId();
        }
        return nextId("S", ids, spotCount);
    }

    private String nextEventId() {
        String[] ids = new String[eventCount];
        for (int i = 0; i < eventCount; i++) {
            ids[i] = events[i].getEventId();
        }
        return nextId("E", ids, eventCount);
    }

    private String nextLogId() {
        String[] ids = new String[logCount];
        for (int i = 0; i < logCount; i++) {
            ids[i] = logs[i].getLogId();
        }
        return nextId("L", ids, logCount);
    }

    // ---------- users ----------

    public User findUserById(String userId) {
        if (userId == null) {
            return null;
        }
        for (int i = 0; i < userCount; i++) {
            if (users[i].getUserId().equals(userId)) {
                return users[i];
            }
        }
        return null;
    }

    // Returns the new user, or null for an invalid role (caller maps to
    // ERROR|InvalidInput|Invalid role per the API contract).
    public User registerUser(String name, String role) {
        if (name == null || name.trim().isEmpty()) {
            return null;
        }
        String trimmedName = name.trim();
        User user;
        if ("LOCAL".equals(role)) {
            user = new LocalVolunteer(nextUserId(), trimmedName, 0);
        } else if ("TOURIST".equals(role)) {
            user = new TouristVolunteer(nextUserId(), trimmedName, 0);
        } else if ("ORGANIZER".equals(role)) {
            user = new Organizer(nextUserId(), trimmedName, 0);
        } else if ("GOV".equals(role)) {
            user = new GovEmployee(nextUserId(), trimmedName, 0);
        } else {
            return null;
        }
        users[userCount] = user;
        userCount++;
        fileManager.saveUsers(this);
        return user;
    }

    // ---------- leaderboard (Bubble Sort on a copied array) ----------

    // Lines: Rank|Name|Role|Points|Level|Badge, or "" when no users exist.
    public String getLeaderboard() {
        if (userCount == 0) {
            return "";
        }
        User[] sorted = new User[userCount];
        for (int i = 0; i < userCount; i++) {
            sorted[i] = users[i];
        }
        for (int i = 0; i < sorted.length - 1; i++) {
            for (int j = 0; j < sorted.length - 1 - i; j++) {
                if (sorted[j].getPoints() < sorted[j + 1].getPoints()) {
                    User temp = sorted[j];
                    sorted[j] = sorted[j + 1];
                    sorted[j + 1] = temp;
                }
            }
        }
        String result = "";
        for (int i = 0; i < sorted.length; i++) {
            User u = sorted[i];
            if (i > 0) {
                result += "\n";
            }
            result += (i + 1) + "|" + u.getName() + "|" + u.getRole() + "|"
                    + u.getPoints() + "|" + u.getLevel() + "|" + u.getBadgeName();
        }
        return result;
    }

    // ---------- spots ----------

    // Lines per schema, or "" when no spots exist.
    public String getAllSpotsText() {
        if (spotCount == 0) {
            return "";
        }
        String result = "";
        for (int i = 0; i < spotCount; i++) {
            BaliSpot spot = spots[i];
            String line;
            if (spot instanceof BinSpot) {
                BinSpot bin = (BinSpot) spot;
                line = "BIN|" + bin.getSpotId() + "|" + bin.getAreaName() + "|"
                        + bin.getDescription() + "|" + bin.getBinCategories() + "|NONE";
            } else {
                DirtySpot dirty = (DirtySpot) spot;
                String photo = dirty.getEvidencePhotoPath();
                if (photo == null || photo.isEmpty()) {
                    photo = "NONE";
                }
                line = "DIRTY|" + dirty.getSpotId() + "|" + dirty.getAreaName() + "|"
                        + dirty.getDescription() + "|" + dirty.getReportedByUserId() + "|"
                        + dirty.getStatus() + "|" + photo;
            }
            if (i > 0) {
                result += "\n";
            }
            result += line;
        }
        return result;
    }

    // Returns the new BinSpot, or throws UnauthorizedAccessException when the
    // user is missing or not a GovEmployee.
    public BinSpot addBinSpot(String userId, String area, String desc, String bins)
            throws UnauthorizedAccessException {
        User user = findUserById(userId);
        if (!(user instanceof GovEmployee)) {
            throw new UnauthorizedAccessException("Only Gov Employees can add bin spots");
        }
        String safeArea = area == null ? "" : area.trim();
        String safeDesc = desc == null ? "" : desc.trim();
        String safeBins = bins == null || bins.trim().isEmpty() ? "General" : bins.trim();
        BinSpot spot = new BinSpot(nextSpotId(), safeArea, safeDesc, safeBins);
        spots[spotCount] = spot;
        spotCount++;
        fileManager.saveSpots(this);
        return spot;
    }

    // Returns the new DirtySpot, or null when area or description is blank
    // (caller maps to ERROR|InvalidInput|Area and description required).
    public DirtySpot reportDirtySpot(String userId, String area, String desc) {
        String safeArea = area == null ? "" : area.trim();
        String safeDesc = desc == null ? "" : desc.trim();
        if (safeArea.isEmpty() || safeDesc.isEmpty()) {
            return null;
        }
        // reporter may be any registered user; unauthenticated reports are rejected
        if (findUserById(userId) == null) {
            return null;
        }
        DirtySpot spot = new DirtySpot(nextSpotId(), safeArea, safeDesc,
                userId, DirtySpot.PENDING, "");
        spots[spotCount] = spot;
        spotCount++;
        fileManager.saveSpots(this);
        return spot;
    }

    // Marks a PENDING dirty spot CLEANED. Points are only ever awarded once:
    // already-CLEANED spots are rejected before any validation runs.
    public String verifyDirtySpot(String userId, String spotId, String photoPath)
            throws MissingEvidenceException, UnauthorizedAccessException {
        User verifier = findUserById(userId);
        if (!(verifier instanceof GovEmployee)) {
            throw new UnauthorizedAccessException("Only Gov Employees can verify cleanups");
        }
        DirtySpot spot = findDirtySpotById(spotId);
        if (spot == null) {
            return null;
        }
        if (DirtySpot.CLEANED.equals(spot.getStatus())) {
            throw new UnauthorizedAccessException("Spot already cleaned; no points awarded");
        }
        if (photoPath == null || photoPath.trim().isEmpty()) {
            throw new MissingEvidenceException("Valid .jpg/.png photo path required");
        }
        String trimmed = photoPath.trim();
        String lower = trimmed.toLowerCase();
        if (!lower.endsWith(".jpg") && !lower.endsWith(".jpeg") && !lower.endsWith(".png")) {
            throw new MissingEvidenceException("Valid .jpg/.png photo path required");
        }
        spot.setStatus(DirtySpot.CLEANED);
        spot.setEvidencePhotoPath(trimmed);
        // +15 REPORT_VERIFIED goes to the original reporter (LocalVolunteers only,
        // getBonusPoints returns 0 for every other role).
        User reporter = findUserById(spot.getReportedByUserId());
        if (reporter != null) {
            reporter.addPoints(reporter.getBonusPoints("REPORT_VERIFIED"));
        }
        // +30 VERIFY_CLEANUP for the Gov verifier.
        verifier.addPoints(verifier.getBonusPoints("VERIFY_CLEANUP"));
        fileManager.saveSpots(this);
        fileManager.saveUsers(this);
        return "Spot marked CLEANED";
    }

    private DirtySpot findDirtySpotById(String spotId) {
        if (spotId == null) {
            return null;
        }
        for (int i = 0; i < spotCount; i++) {
            if (spots[i] instanceof DirtySpot && spots[i].getSpotId().equals(spotId)) {
                return (DirtySpot) spots[i];
            }
        }
        return null;
    }

    // ---------- events ----------

    // Lines: EventID|Title|Category|Date|MaxCap|Count|P1,P2, or "" when none exist.
    public String getEventsText() {
        if (eventCount == 0) {
            return "";
        }
        String result = "";
        for (int i = 0; i < eventCount; i++) {
            CleanupEvent e = events[i];
            if (i > 0) {
                result += "\n";
            }
            result += e.getEventId() + "|" + e.getTitle() + "|" + e.getCategory() + "|"
                    + e.getDate() + "|" + e.getMaxCap() + "|" + e.getParticipantCount()
                    + "|" + e.getParticipantListText();
        }
        return result;
    }

    // Returns the new event, null for bad input, or throws
    // UnauthorizedAccessException when the user is not an Organizer.
    public CleanupEvent createEvent(String userId, String title, String category,
            String date, int maxCap) throws UnauthorizedAccessException {
        User user = findUserById(userId);
        if (!(user instanceof Organizer)) {
            throw new UnauthorizedAccessException("Only Organizers can create events");
        }
        String safeTitle = title == null ? "" : title.trim();
        String safeCategory = category == null ? "" : category.trim();
        String safeDate = date == null ? "" : date.trim();
        if (safeTitle.isEmpty() || safeCategory.isEmpty() || safeDate.isEmpty() || maxCap < 1) {
            return null;
        }
        CleanupEvent event = new CleanupEvent(nextEventId(), safeTitle, safeCategory,
                safeDate, maxCap);
        events[eventCount] = event;
        eventCount++;
        // +50 HOST_EVENT, awarded only to Organizers.
        user.addPoints(user.getBonusPoints("HOST_EVENT"));
        fileManager.saveEvents(this);
        fileManager.saveUsers(this);
        return event;
    }

    // Duplicate join is checked BEFORE capacity so a repeat member is never
    // told the event is full (which would hide the real reason).
    public String joinEvent(String userId, String eventId)
            throws DuplicateJoinException, EventFullException {
        User user = findUserById(userId);
        if (user == null) {
            return null;
        }
        CleanupEvent event = findEventById(eventId);
        if (event == null) {
            return null;
        }
        if (event.hasParticipant(userId)) {
            throw new DuplicateJoinException("Already joined this event");
        }
        if (event.isFull()) {
            throw new EventFullException("Event is already full!");
        }
        event.addParticipant(userId);
        // +20 JOIN_EVENT, awarded only to TouristVolunteers.
        user.addPoints(user.getBonusPoints("JOIN_EVENT"));
        fileManager.saveEvents(this);
        fileManager.saveUsers(this);
        return "Joined event!";
    }

    private CleanupEvent findEventById(String eventId) {
        if (eventId == null) {
            return null;
        }
        for (int i = 0; i < eventCount; i++) {
            if (events[i].getEventId().equals(eventId)) {
                return events[i];
            }
        }
        return null;
    }

    // ---------- trash logs ----------

    // Returns "points|Level X|Badge", or null when user/event is missing
    // (caller maps to ERROR|NotFound). Throws InvalidTrashInputException for
    // weightKg <= 0.0 or > 500.0.
    public String logTrash(String userId, String eventId, String type, double weightKg)
            throws InvalidTrashInputException {
        if (weightKg <= 0.0 || weightKg > 500.0) {
            throw new InvalidTrashInputException("Weight must be > 0 and <= 500 kg");
        }
        User user = findUserById(userId);
        if (user == null) {
            return null;
        }
        String safeType = type == null || type.trim().isEmpty() ? "General" : type.trim();
        int points = (int) (weightKg * 10);
        user.addPoints(points);
        TrashLog log = new TrashLog(nextLogId(), userId, eventId, safeType, weightKg, points);
        logs[logCount] = log;
        logCount++;
        fileManager.saveLogs(this);
        fileManager.saveUsers(this);
        return points + "|Level " + user.getLevel() + "|" + user.getBadgeName();
    }

    // ---------- summary report ----------

    // Builds totals + top volunteers and writes data/cleanup_report.txt.
    public String generateSummaryReport() {
        double totalKg = 0.0;
        int cleanedSpots = 0;
        for (int i = 0; i < logCount; i++) {
            totalKg += logs[i].getWeightKg();
        }
        for (int i = 0; i < spotCount; i++) {
            if (spots[i] instanceof DirtySpot
                    && DirtySpot.CLEANED.equals(((DirtySpot) spots[i]).getStatus())) {
                cleanedSpots++;
            }
        }
        User top = null;
        for (int i = 0; i < userCount; i++) {
            if (top == null || users[i].getPoints() > top.getPoints()) {
                top = users[i];
            }
        }
        String report = "Total trash collected: " + totalKg + " kg"
                + "\nCleaned spots: " + cleanedSpots
                + "\nTop volunteer: " + (top == null ? "None" : top.getName() + " ("
                        + top.getPoints() + " pts)");
        fileManager.writeSummaryReport(report);
        return report;
    }
}
