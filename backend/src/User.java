// ==================== 1. User.java ====================
// Written by Member 1 (Data Model Architect).
// User is the ABSTRACT parent class for all four user roles:
// LocalVolunteer, TouristVolunteer, Organizer and GovEmployee.
// It stores the shared data (id, name, points, level) and shared behaviour
// (addPoints, getBadgeName, toFileString) that every user inherits.
public abstract class User {
    // Encapsulated fields (WIX1002 Ch.8): private so outsiders
    // must go through getters/methods instead of touching the data directly.
    private String userId;   // unique ID, e.g. "U001"
    private String name;     // display name of the user
    private int points;      // eco points earned by doing good actions
    private int level;       // level = (points / 100) + 1, auto-recalculated

    // Login credentials (public-auth hardening). Both are plain hex strings
    // produced by Member 2's PasswordUtil (SecureRandom salt + SHA-256 hash);
    // this class only stores them, it never hashes anything itself. Empty
    // strings mean "no password set yet" - legacy users before the migration.
    // Hex contains only 0-9a-f, so the pipe-delimited file format stays safe.
    private String passwordSalt;
    private String passwordHash;

    // Profile picture: the file name of a photo in data/photos/ (uploaded
    // through POST /api/photo), or "" for the default pixel avatar.
    private String avatarPhoto;

    // Parameterised constructor with the "this" keyword (WIX1002 Ch.8).
    // Level is derived immediately from the starting points. Used by the
    // four subclasses and by registration: a brand-new user has no stored
    // credentials yet (Member 2's registerUser sets them right after).
    public User(String userId, String name, int points) {
        this.userId = userId;             // "this.userId" = the field, "userId" = the parameter
        this.name = name;
        this.points = points;
        this.level = (points / 100) + 1;  // integer division: 250 points -> level 3
        this.passwordSalt = "";
        this.passwordHash = "";
        this.avatarPhoto = "";
    }

    // Overloaded constructor (WIX1002 Ch.8: constructor overloading) so
    // FileManager can rebuild a user from users.txt WITH stored credentials
    // (7-field line) or without (old 5-field line: pass "" for both).
    // overloading, not overriding - same class, different parameter lists.
    public User(String userId, String name, int points,
            String passwordSalt, String passwordHash) {
        this(userId, name, points);       // reuse the shorter constructor
        setPasswordCredentials(passwordSalt, passwordHash);
    }

    // ---- Getters: read-only access to the private fields ----
    public String getUserId() { return userId; }
    public String getName() { return name; }
    public int getPoints() { return points; }
    public int getLevel() { return level; }

    // ---- Login credentials ----

    // Stores the salt + hash pair. Member 2 calls this when registering a
    // user or when a legacy user sets their password on first login
    // (self-service migration). null is normalised to "" so toFileString()
    // never prints "null" into users.txt.
    public void setPasswordCredentials(String passwordSalt, String passwordHash) {
        this.passwordSalt = passwordSalt == null ? "" : passwordSalt;
        this.passwordHash = passwordHash == null ? "" : passwordHash;
    }

    // ---- Profile picture ----
    // null is normalised to "" and '|' or line breaks are refused, so the
    // value can never corrupt the pipe-delimited users.txt line.
    public String getAvatarPhoto() { return avatarPhoto; }

    public void setAvatarPhoto(String avatarPhoto) {
        String value = avatarPhoto == null ? "" : avatarPhoto.trim();
        if (value.indexOf('|') >= 0 || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0) {
            value = "";
        }
        this.avatarPhoto = value;
    }

    public String getPasswordSalt() { return passwordSalt; }
    public String getPasswordHash() { return passwordHash; }

    // False while the account still has no password (pre-migration legacy
    // account). Member 2's authenticate() uses this to tell "needs the
    // first-login password setup" apart from "wrong password".
    public boolean hasPassword() {
        return !passwordSalt.isEmpty() && !passwordHash.isEmpty();
    }

    // Adds eco points and automatically refreshes the level.
    public void addPoints(int pts) {
        this.points += pts;               // e.g. 120 + 50 = 170
        this.level = (this.points / 100) + 1;  // 170 points -> level 2
    }

    // Sync merge setters: overwrite the whole row from a remote copy.
    // Level is recomputed by addPoints so it never drifts out of sync.
    public void setName(String name) {
        this.name = name == null ? "" : name;
    }

    public void setPoints(int points) {
        this.points = points;
        this.level = (points / 100) + 1;
    }

    // Returns a badge title depending on the total points.
    public String getBadgeName() {
        if (points >= 300) {
            return "Knight of Bali";      // highest badge
        } else if (points >= 150) {
            return "Beach Guardian";      // middle badge
        } else {
            return "Bali Scout";          // starter badge
        }
    }

    // ---- Tiers (Subak redesign) ----
    // Five Bali-themed tiers decided from the level, so every frontend
    // shows the same tier without computing it. Each tier has a planned
    // partner reward (real partners not yet confirmed).
    //   1 Canang       Lv 1-2   digital volunteer certificate
    //   2 Penjor       Lv 3-4   priority sign-up for full events
    //   3 Subak        Lv 5-7   partner cafe and merch discount
    //   4 Barong       Lv 8-10  free entry to a partner cultural site
    //   5 Naga Basuki  Lv 11+   invited to host events, public recognition
    public static final String[] TIER_NAMES =
            {"Canang", "Penjor", "Subak", "Barong", "Naga Basuki"};
    public static final int[] TIER_MIN_LEVEL = {1, 3, 5, 8, 11};
    public static final String[] TIER_MEANINGS = {
        "The daily palm-leaf offering - every clean-up starts with a small gift",
        "The bamboo pole raised for Galungan - you stand out in your village",
        "The rice-terrace water co-op - you keep the island working together",
        "The protector spirit of the barong dance - you guard the island",
        "The dragon guardian of Besakih - the island's highest protector"
    };
    public static final String[] TIER_REWARDS = {
        "Digital volunteer certificate",
        "Priority sign-up for full events",
        "Partner cafe and merch discount",
        "Free entry to a partner cultural site",
        "Invited to host events and public recognition"
    };

    // 1-based tier number for a level (static so the leaderboard and the
    // tier list use the exact same rule).
    public static int tierForLevel(int level) {
        int tier = 1;
        for (int i = 0; i < TIER_MIN_LEVEL.length; i++) {
            if (level >= TIER_MIN_LEVEL[i]) {
                tier = i + 1;
            }
        }
        return tier;
    }

    public int getTierNumber() { return tierForLevel(level); }
    public String getTierName() { return TIER_NAMES[getTierNumber() - 1]; }

    // Permission checks. Default is "no" for ordinary users;
    // Organizer / GovEmployee override these in their subclasses.
    public boolean canCreateEvent() { return false; }
    public boolean canVerifyCleanup() { return false; }

    // Abstract methods (must be implemented by each subclass).
    // Each user role returns its own role code and its own bonus rule.
    public abstract String getRole();
    public abstract int calculateBonusPoints(String action);

    // Serialises this user into one pipe-separated line for users.txt.
    // The role code is written first so Member 2 knows which subclass
    // to rebuild when reading the file back.
    // Fields 6-7 (salt, hash) are appended at the end only: old 5-field
    // lines still load, and a user without a password writes two empty
    // trailing fields (""|"") rather than a shorter line, so Member 2's
    // split("\\|", -1) parser can always rely on the width.
    // Field 8 (avatar photo file name, "" for none) was added for the
    // profile picture; 5- and 7-field lines from older files still load.
    public String toFileString() {
        return getRole() + "|" + userId + "|" + name + "|" + points + "|" + level
                + "|" + passwordSalt + "|" + passwordHash + "|" + avatarPhoto;
    }

    // Sync layer timestamp: when this row was last changed (cloud copy's
    // updated_at). NOT written to users.txt - the file format is frozen;
    // EPOCH means "loaded from file, never synced".
    private java.time.Instant updatedAt = java.time.Instant.EPOCH;

    public java.time.Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(java.time.Instant updatedAt) {
        this.updatedAt = updatedAt == null ? java.time.Instant.EPOCH : updatedAt;
    }
}
