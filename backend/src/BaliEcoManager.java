import exceptions.DuplicateJoinException;
import exceptions.EventClosedException;
import exceptions.EventFullException;
import exceptions.InvalidTrashInputException;
import exceptions.MissingEvidenceException;
import exceptions.UnauthorizedAccessException;
import exceptions.UnverifiedEvidenceException;

// Core business logic (Member 2). Plain arrays + int counters only;
// linear search, Bubble Sort on a copied array for the leaderboard.
// Every mutating method saves to data/*.txt immediately via FileManager.
// Uses Member 1's model classes (calculateBonusPoints, canCreateEvent,
// canVerifyCleanup, markAsCleaned, getSpotType, toFileString).
public class BaliEcoManager {
    private static final int MAX_USERS = 100;
    private static final int MAX_SPOTS = 100;
    private static final int MAX_EVENTS = 50;
    private static final int MAX_LOGS = 200;
    // Organizer-set event reward range (Subak redesign).
    public static final int MAX_EVENT_POINTS = 200;

    private User[] users = new User[MAX_USERS];
    private int userCount = 0;
    private BaliSpot[] spots = new BaliSpot[MAX_SPOTS];
    private int spotCount = 0;
    private CleanupEvent[] events = new CleanupEvent[MAX_EVENTS];
    private int eventCount = 0;
    private TrashLog[] logs = new TrashLog[MAX_LOGS];
    private int logCount = 0;

    // AI verdicts for stored photos, kept in plain parallel arrays (no
    // Collections): verdictPhotos[i] -> verdictValues[i] = "rubbish|...",
    // "clean|..." or "unsure|...". reportDirtySpot refuses a photo that the
    // vision model already judged clean, so the rule holds even if a client
    // skips the check.
    private static final int MAX_VERDICTS = 200;
    private String[] verdictPhotos = new String[MAX_VERDICTS];
    private String[] verdictValues = new String[MAX_VERDICTS];
    private int verdictCount = 0;

    private FileManager fileManager;

    public BaliEcoManager(FileManager fileManager) {
        this.fileManager = fileManager;
        this.fileManager.loadAll(this);
    }

    // ---------- AI photo verdicts ----------

    // Stores (or replaces) the verdict for one stored photo file name.
    public void recordPhotoVerdict(String photoFileName, String verdict) {
        if (photoFileName == null || photoFileName.trim().isEmpty()) {
            return;
        }
        String name = photoFileName.trim();
        for (int i = 0; i < verdictCount; i++) {
            if (name.equals(verdictPhotos[i])) {
                verdictValues[i] = verdict;
                return;
            }
        }
        int slot = verdictCount < MAX_VERDICTS ? verdictCount : MAX_VERDICTS - 1;
        verdictPhotos[slot] = name;
        verdictValues[slot] = verdict;
        if (verdictCount < MAX_VERDICTS) {
            verdictCount++;
        }
    }

    // "" when the photo was never checked (AI offline, or uploaded elsewhere).
    public String photoVerdict(String photoFileName) {
        if (photoFileName == null || photoFileName.trim().isEmpty()) {
            return "";
        }
        String name = photoFileName.trim();
        for (int i = 0; i < verdictCount; i++) {
            if (name.equals(verdictPhotos[i])) {
                return verdictValues[i] == null ? "" : verdictValues[i];
            }
        }
        return "";
    }

    // The server's rule for a dirty-spot report: a photo the vision model
    // explicitly judged "clean" is refused. An unchecked photo (AI offline)
    // or an "unsure" / "rubbish" verdict passes.
    public void checkEvidence(String photoFileName) throws UnverifiedEvidenceException {
        String verdict = photoVerdict(photoFileName);
        if (verdict.startsWith("clean")) {
            String detail = verdict.indexOf('|') >= 0
                    ? verdict.substring(verdict.indexOf('|') + 1) : "";
            throw new UnverifiedEvidenceException("The AI saw no rubbish in this photo"
                    + (detail.isEmpty() ? "" : ": " + detail));
        }
    }

    // ---------- load hooks used by FileManager during startup reload ----------
    // Records beyond capacity are dropped WITH a warning: without it, the
    // next save would silently rewrite the file without the dropped lines.

    public void addLoadedUser(User user) {
        if (userCount < MAX_USERS) {
            users[userCount] = user;
            userCount++;
        } else {
            System.err.println("WARNING: users.txt has more than " + MAX_USERS
                    + " records; " + user.getUserId() + " was dropped and will be "
                    + "erased from the file on the next save.");
        }
    }

    public void addLoadedSpot(BaliSpot spot) {
        if (spotCount < MAX_SPOTS) {
            spots[spotCount] = spot;
            spotCount++;
        } else {
            System.err.println("WARNING: spots.txt has more than " + MAX_SPOTS
                    + " records; " + spot.getSpotId() + " was dropped and will be "
                    + "erased from the file on the next save.");
        }
    }

    public void addLoadedEvent(CleanupEvent event) {
        if (eventCount < MAX_EVENTS) {
            events[eventCount] = event;
            eventCount++;
        } else {
            System.err.println("WARNING: events.txt has more than " + MAX_EVENTS
                    + " records; " + event.getEventId() + " was dropped and will be "
                    + "erased from the file on the next save.");
        }
    }

    public void addLoadedLog(TrashLog log) {
        if (logCount < MAX_LOGS) {
            logs[logCount] = log;
            logCount++;
        } else {
            System.err.println("WARNING: logs.txt has more than " + MAX_LOGS
                    + " records; " + log.getLogId() + " was dropped and will be "
                    + "erased from the file on the next save.");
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

    // Legacy overload kept so ConsoleMenu / SmokeTest / old callers keep
    // compiling while Member 3 wires the password flow: registers the user
    // WITHOUT credentials (first login sets the password, same self-service
    // migration as pre-existing users).
    public User registerUser(String name, String role) {
        return registerUser(name, role, null);
    }

    // Returns the new user, or null for an invalid name/role or a password
    // shorter than MIN_PASSWORD_CHARS (callers map null to their contract
    // error; ApiServer distinguishes and reports the reason). The salted
    // hash is computed by PasswordUtil and stored via Member 1's
    // setPasswordCredentials, never in plain text.
    public User registerUser(String name, String role, String password) {
        if (name == null || name.trim().isEmpty()) {
            return null;
        }
        if (password != null && password.length() < MIN_PASSWORD_CHARS) {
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
        if (userCount >= MAX_USERS) {
            throw new IllegalStateException("User storage is full ("
                    + MAX_USERS + "); cannot register " + trimmedName);
        }
        if (password != null) {
            String salt = PasswordUtil.newSalt();
            user.setPasswordCredentials(salt, PasswordUtil.hash(password, salt));
        }
        users[userCount] = user;
        userCount++;
        fileManager.saveUsers(this);
        return user;
    }

    // ---------- password authentication (public-auth hardening) ----------

    // Returns the user on success, null on any failure (unknown ID, wrong
    // password, or a legacy account whose setup password was too short).
    // Callers report a generic "invalid user ID or password" so an
    // attacker cannot probe which IDs exist.
    //
    // Legacy migration: a user loaded from an old 5-field users.txt line
    // has no stored password (hasPassword() == false). The FIRST
    // successful login with a password of at least MIN_PASSWORD_CHARS
    // stores its salted hash and persists it - self-service migration,
    // no admin action and no data loss. Until that first login the
    // account still accepts this one-time setup; afterwards the normal
    // verify() path applies.
    public User authenticate(String userId, String password) {
        User user = findUserById(userId);
        if (user == null || password == null) {
            return null;
        }
        if (!user.hasPassword()) {
            if (password.length() < MIN_PASSWORD_CHARS) {
                return null;
            }
            String salt = PasswordUtil.newSalt();
            user.setPasswordCredentials(salt, PasswordUtil.hash(password, salt));
            fileManager.saveUsers(this);
            return user;
        }
        if (!PasswordUtil.verify(password, user.getPasswordSalt(), user.getPasswordHash())) {
            return null;
        }
        return user;
    }

    // ---------- session store (plain arrays + int counter) ----------
    // Parallel arrays, exactly like CleanupEvent's participant list: no
    // Collections. Tokens are 32-hex-char random strings from
    // PasswordUtil.newToken(); the expiry timestamp keeps the 24-hour
    // rule. Sessions live in memory only - a restart logs everyone out,
    // which is the safe default for a plain-HTTP demo deployment.

    private static final int MAX_SESSIONS = 500;
    private static final long SESSION_LIFETIME_MS = 24L * 60L * 60L * 1000L;
    private static final int MIN_PASSWORD_CHARS = 6;

    private String[] sessionTokens = new String[MAX_SESSIONS];
    private String[] sessionUserIds = new String[MAX_SESSIONS];
    private long[] sessionExpiresAt = new long[MAX_SESSIONS];
    private int sessionCount = 0;

    // Creates a session and returns its token, or null when the user does
    // not exist. Expired sessions are pruned first; if the store is still
    // full afterwards, the oldest session is evicted (left-shift idiom,
    // same as every other deletion in this class) so a login can never
    // fail just because inactive sessions pile up.
    public String createSession(String userId) {
        if (findUserById(userId) == null) {
            return null;
        }
        pruneExpiredSessions();
        if (sessionCount >= MAX_SESSIONS) {
            removeSessionAt(0);
        }
        String token = PasswordUtil.newToken();
        sessionTokens[sessionCount] = token;
        sessionUserIds[sessionCount] = userId;
        sessionExpiresAt[sessionCount] = System.currentTimeMillis() + SESSION_LIFETIME_MS;
        sessionCount++;
        return token;
    }

    // Returns the userId the token belongs to, or null for an unknown,
    // expired, or revoked token. This is the single check ApiServer
    // performs on every token-authenticated call.
    public String resolveSession(String token) {
        if (token == null || token.trim().isEmpty()) {
            return null;
        }
        String trimmed = token.trim();
        long now = System.currentTimeMillis();
        for (int i = 0; i < sessionCount; i++) {
            if (trimmed.equals(sessionTokens[i])) {
                if (now >= sessionExpiresAt[i]) {
                    removeSessionAt(i);
                    return null;
                }
                return sessionUserIds[i];
            }
        }
        return null;
    }

    // Logout: removes the session for this token (no-op when unknown).
    public void invalidateSession(String token) {
        if (token == null) {
            return;
        }
        String trimmed = token.trim();
        for (int i = 0; i < sessionCount; i++) {
            if (trimmed.equals(sessionTokens[i])) {
                removeSessionAt(i);
                return;
            }
        }
    }

    // Left-shift deletion over parallel arrays: everything after the
    // removed slot moves up one, count drops. O(n) like the rest of the
    // store; n <= 500 so this is instant at demo scale.
    private void removeSessionAt(int index) {
        for (int i = index; i < sessionCount - 1; i++) {
            sessionTokens[i] = sessionTokens[i + 1];
            sessionUserIds[i] = sessionUserIds[i + 1];
            sessionExpiresAt[i] = sessionExpiresAt[i + 1];
        }
        sessionCount--;
        sessionTokens[sessionCount] = null;
        sessionUserIds[sessionCount] = null;
    }

    // Drops every session whose 24 hours are over, using the same
    // left-shift loop; called by createSession so growth self-cleans.
    private void pruneExpiredSessions() {
        long now = System.currentTimeMillis();
        for (int i = sessionCount - 1; i >= 0; i--) {
            if (now >= sessionExpiresAt[i]) {
                removeSessionAt(i);
            }
        }
    }

    // ---------- leaderboard (Bubble Sort on a copied array) ----------

    // Lines: Rank|Name|Role|Points|Level|Badge|Tier|AvatarPhoto, or "" when
    // no users exist. Tier and avatar are appended last so older readers of
    // the first fields still work.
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
                    + u.getPoints() + "|" + u.getLevel() + "|" + u.getBadgeName()
                    + "|" + u.getTierName() + "|" + u.getAvatarPhoto();
        }
        return result;
    }

    // ---------- tiers (Subak redesign) ----------

    // Lines: Tier|Name|MinLevel|MaxLevel|Meaning|Reward (MaxLevel "+" for
    // the top tier). The rule itself lives in User.tierForLevel.
    public String getTiersText() {
        String result = "";
        for (int i = 0; i < User.TIER_NAMES.length; i++) {
            if (i > 0) {
                result += "\n";
            }
            String max = i + 1 < User.TIER_MIN_LEVEL.length
                    ? String.valueOf(User.TIER_MIN_LEVEL[i + 1] - 1) : "+";
            result += (i + 1) + "|" + User.TIER_NAMES[i] + "|" + User.TIER_MIN_LEVEL[i]
                    + "|" + max + "|" + User.TIER_MEANINGS[i] + "|" + User.TIER_REWARDS[i];
        }
        return result;
    }

    // ---------- spots ----------

    // Lines per the spots.txt schema, or "" when no spots exist.
    public String getAllSpotsText() {
        if (spotCount == 0) {
            return "";
        }
        String result = "";
        for (int i = 0; i < spotCount; i++) {
            if (i > 0) {
                result += "\n";
            }
            result += spots[i].toFileString();
        }
        return result;
    }

    // Returns the new BinSpot, or throws UnauthorizedAccessException when the
    // user is missing or cannot verify cleanups (GovEmployee only).
    public BinSpot addBinSpot(String userId, String area, String desc, String bins)
            throws UnauthorizedAccessException {
        return addBinSpot(userId, area, desc, bins, 0.0, 0.0);
    }

    // Map-aware overload: the pin position comes from the GUI (GPS or tap).
    // An invalid pair is normalised to 0,0 = unknown by the model.
    public BinSpot addBinSpot(String userId, String area, String desc, String bins,
            double latitude, double longitude) throws UnauthorizedAccessException {
        User user = findUserById(userId);
        if (user == null || !user.canVerifyCleanup()) {
            throw new UnauthorizedAccessException("Only Gov Employees can add bin spots");
        }
        String safeArea = area == null ? "" : area.trim();
        String safeDesc = desc == null ? "" : desc.trim();
        String safeBins = bins == null || bins.trim().isEmpty() ? "General" : bins.trim();
        safeBins = safeBins.replace("|", "/");   // '|' would corrupt spots.txt
        if (spotCount >= MAX_SPOTS) {
            throw new IllegalStateException("Spot storage is full ("
                    + MAX_SPOTS + "); cannot add bin spot " + safeArea);
        }
        BinSpot spot = new BinSpot(nextSpotId(), safeArea, safeDesc, safeBins,
                latitude, longitude);
        spots[spotCount] = spot;
        spotCount++;
        fileManager.saveSpots(this);
        return spot;
    }

    // Returns the new DirtySpot, or null when area or description is blank
    // (caller maps to ERROR|InvalidInput|Area and description required).
    public DirtySpot reportDirtySpot(String userId, String area, String desc) {
        return reportDirtySpot(userId, area, desc, "", 0.0, 0.0);
    }

    // Map-aware overload: the reporter's camera picture (stored file name)
    // and the pin position are carried into the DirtySpot.
    public DirtySpot reportDirtySpot(String userId, String area, String desc,
            String photoFileName, double latitude, double longitude) {
        String safeArea = area == null ? "" : area.trim();
        String safeDesc = desc == null ? "" : desc.trim();
        if (safeArea.isEmpty() || safeDesc.isEmpty()) {
            return null;
        }
        // reporter must be a registered user; anonymous reports are rejected
        if (findUserById(userId) == null) {
            return null;
        }
        if (spotCount >= MAX_SPOTS) {
            throw new IllegalStateException("Spot storage is full ("
                    + MAX_SPOTS + "); cannot report dirty spot " + safeArea);
        }
        String safePhoto = photoFileName == null ? "" : photoFileName.trim();
        DirtySpot spot = new DirtySpot(nextSpotId(), safeArea, safeDesc,
                userId, "PENDING", safePhoto, latitude, longitude);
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
        if (verifier == null || !verifier.canVerifyCleanup()) {
            throw new UnauthorizedAccessException("Only Gov Employees can verify cleanups");
        }
        DirtySpot spot = findDirtySpotById(spotId);
        if (spot == null) {
            return null;
        }
        if ("CLEANED".equals(spot.getStatus())) {
            throw new UnauthorizedAccessException("Spot already cleaned; no points awarded");
        }
        if (photoPath == null || photoPath.trim().isEmpty()) {
            throw new MissingEvidenceException("Valid .jpg/.png photo path required");
        }
        String trimmed = photoPath.trim();
        // A Windows path is copied into data/photos/ so other users can open
        // it; a bare stored file name is kept as it is.
        String stored = trimmed;
        if (trimmed.indexOf('\\') >= 0 || trimmed.indexOf('/') >= 0) {
            try {
                byte[] bytes = java.nio.file.Files.readAllBytes(
                        java.nio.file.Paths.get(trimmed));
                String name = fileManager.storePhoto(bytes, spotId);
                if (name != null) {
                    stored = name;
                }
            } catch (Exception e) {
                // keep the original path: the extension check below decides
            }
        }
        String lower = stored.toLowerCase();
        if (!lower.endsWith(".jpg") && !lower.endsWith(".jpeg") && !lower.endsWith(".png")) {
            throw new MissingEvidenceException("Valid .jpg/.png photo path required");
        }
        spot.markAsCleaned(stored);
        // +15 REPORT_VERIFIED goes to the original reporter (LocalVolunteers
        // only; calculateBonusPoints returns 0 for every other role).
        User reporter = findUserById(spot.getReportedByUserId());
        if (reporter != null) {
            reporter.addPoints(reporter.calculateBonusPoints("REPORT_VERIFIED"));
        }
        // +30 VERIFY_CLEANUP for the Gov verifier.
        verifier.addPoints(verifier.calculateBonusPoints("VERIFY_CLEANUP"));
        fileManager.saveSpots(this);
        fileManager.saveUsers(this);
        return "Spot marked CLEANED";
    }

    private DirtySpot findDirtySpotById(String spotId) {
        if (spotId == null) {
            return null;
        }
        for (int i = 0; i < spotCount; i++) {
            if ("DIRTY".equals(spots[i].getSpotType())
                    && spots[i].getSpotId().equals(spotId)) {
                return (DirtySpot) spots[i];
            }
        }
        return null;
    }

    // ---------- events ----------

    // Lines: EventID|Title|Category|Date|MaxCap|Count|P1,P2, or "" when none.
    public String getEventsText() {
        if (eventCount == 0) {
            return "";
        }
        String result = "";
        for (int i = 0; i < eventCount; i++) {
            if (i > 0) {
                result += "\n";
            }
            result += events[i].toFileString();
        }
        return result;
    }

    // Returns the new event, null for bad input, or throws
    // UnauthorizedAccessException when the user cannot create events.
    public CleanupEvent createEvent(String userId, String title, String category,
            String date, int maxCap) throws UnauthorizedAccessException {
        return createEvent(userId, title, category, date, maxCap, 0.0, 0.0);
    }

    // Map-aware overload: the organizer picks the meeting point on the map.
    public CleanupEvent createEvent(String userId, String title, String category,
            String date, int maxCap, double latitude, double longitude)
            throws UnauthorizedAccessException {
        return createEvent(userId, title, category, date, maxCap, latitude, longitude, 0);
    }

    // Subak overload: the organizer also sets the reward points
    // (0..MAX_EVENT_POINTS) and is recorded as the event's organizer.
    // Out-of-range points return null like any other bad input.
    public CleanupEvent createEvent(String userId, String title, String category,
            String date, int maxCap, double latitude, double longitude, int rewardPoints)
            throws UnauthorizedAccessException {
        if (rewardPoints < 0 || rewardPoints > MAX_EVENT_POINTS) {
            return null;
        }
        User user = findUserById(userId);
        if (user == null || !user.canCreateEvent()) {
            throw new UnauthorizedAccessException("Only Organizers can create events");
        }
        String safeTitle = title == null ? "" : title.trim();
        String safeCategory = category == null ? "" : category.trim();
        String safeDate = date == null ? "" : date.trim();
        if (safeTitle.isEmpty() || safeCategory.isEmpty() || safeDate.isEmpty() || maxCap < 1) {
            return null;
        }
        if (eventCount >= MAX_EVENTS) {
            throw new IllegalStateException("Event storage is full ("
                    + MAX_EVENTS + "); cannot create event " + safeTitle);
        }
        CleanupEvent event = new CleanupEvent(nextEventId(), safeTitle, safeCategory,
                safeDate, maxCap, latitude, longitude);
        event.setRewardPoints(rewardPoints);
        event.setOrganizerId(user.getUserId());
        events[eventCount] = event;
        eventCount++;
        // +50 HOST_EVENT, awarded only to Organizers.
        user.addPoints(user.calculateBonusPoints("HOST_EVENT"));
        fileManager.saveEvents(this);
        fileManager.saveUsers(this);
        return event;
    }

    // Duplicate join is checked BEFORE capacity so a repeat member is never
    // told the event is full (which would hide the real reason).
    // A completed event takes no new participants (EventClosedException).
    public String joinEvent(String userId, String eventId)
            throws DuplicateJoinException, EventFullException, EventClosedException {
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
        if (event.isCompleted()) {
            throw new EventClosedException("This event is already completed");
        }
        if (event.isFull()) {
            throw new EventFullException("Event is already full!");
        }
        event.addParticipant(userId);
        // +20 JOIN_EVENT, awarded only to TouristVolunteers.
        user.addPoints(user.calculateBonusPoints("JOIN_EVENT"));
        fileManager.saveEvents(this);
        fileManager.saveUsers(this);
        return "Joined event!";
    }

    // ---------- organizer controls (Subak redesign) ----------

    // Changes the reward of an open event. Only an organizer who manages
    // the event may do it (its own organizer, or any organizer for an older
    // event with no recorded organizer). Returns null when the user or the
    // event is unknown or the points are out of range.
    public String setEventPoints(String userId, String eventId, int rewardPoints)
            throws UnauthorizedAccessException, EventClosedException {
        User user = findUserById(userId);
        CleanupEvent event = findEventById(eventId);
        if (user == null || event == null) {
            return null;
        }
        if (!user.canCreateEvent() || !event.isManagedBy(user.getUserId())) {
            throw new UnauthorizedAccessException(
                    "Only this event's organizer can change its points");
        }
        if (event.isCompleted()) {
            throw new EventClosedException("This event is already completed");
        }
        if (rewardPoints < 0 || rewardPoints > MAX_EVENT_POINTS) {
            return null;
        }
        event.setRewardPoints(rewardPoints);
        fileManager.saveEvents(this);
        return "Event points set to " + rewardPoints;
    }

    // Marks the event completed and pays its reward to every participant,
    // exactly once. Returns "paidCount|rewardPoints", or null when the
    // user or the event is unknown.
    public String completeEvent(String userId, String eventId)
            throws UnauthorizedAccessException, EventClosedException {
        User user = findUserById(userId);
        CleanupEvent event = findEventById(eventId);
        if (user == null || event == null) {
            return null;
        }
        if (!user.canCreateEvent() || !event.isManagedBy(user.getUserId())) {
            throw new UnauthorizedAccessException(
                    "Only this event's organizer can complete it");
        }
        if (event.isCompleted()) {
            throw new EventClosedException("This event is already completed");
        }
        event.markCompleted();
        int paid = 0;
        for (int i = 0; i < event.getParticipantCount(); i++) {
            User participant = findUserById(event.getParticipantAt(i));
            if (participant != null) {
                participant.addPoints(event.getRewardPoints());
                paid++;
            }
        }
        fileManager.saveEvents(this);
        fileManager.saveUsers(this);
        return paid + "|" + event.getRewardPoints();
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

    // Returns "points|Level X|Badge", or null when the user is missing
    // (caller maps to ERROR|NotFound). Throws InvalidTrashInputException for
    // weightKg <= 0.0 or > 500.0. Base points = (int)(weightKg * 10).
    public String logTrash(String userId, String eventId, String type, double weightKg)
            throws InvalidTrashInputException {
        if (weightKg <= 0.0 || weightKg > 500.0) {
            throw new InvalidTrashInputException("Weight must be > 0 and <= 500 kg");
        }
        User user = findUserById(userId);
        if (user == null) {
            return null;
        }
        // Capacity is checked BEFORE addPoints so a full log store can never
        // award points for a record that was never saved.
        if (logCount >= MAX_LOGS) {
            throw new IllegalStateException("Trash log storage is full ("
                    + MAX_LOGS + "); cannot log trash for " + userId);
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

    // ---------- proof photos (delegated to FileManager) ----------

    public String storeSpotPhoto(byte[] bytes, String spotId) {
        return fileManager.storePhoto(bytes, spotId);
    }

    public byte[] readSpotPhoto(String fileName) {
        return fileManager.readPhoto(fileName);
    }

    public boolean hasSpotPhoto(String fileName) {
        return fileManager.hasPhoto(fileName);
    }

    // ---------- profile picture ----------

    // Sets (or, with "", clears) a user's profile picture. The photo must
    // already be stored in data/photos/ AND have been uploaded by this same
    // user (stored names start with "<UserID>_"), so nobody can borrow
    // another person's picture. Returns false for an unknown user or a
    // photo that fails either check.
    public boolean setUserAvatar(String userId, String photoName) {
        User user = findUserById(userId);
        if (user == null) {
            return false;
        }
        String name = photoName == null ? "" : photoName.trim();
        if (!name.isEmpty()) {
            if (!name.startsWith(user.getUserId() + "_") || !fileManager.hasPhoto(name)) {
                return false;
            }
        }
        user.setAvatarPhoto(name);
        fileManager.saveUsers(this);
        return true;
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
            if ("DIRTY".equals(spots[i].getSpotType())
                    && "CLEANED".equals(((DirtySpot) spots[i]).getStatus())) {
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
