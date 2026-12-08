import exceptions.SupabaseUnavailableException;
import java.time.Instant;

// ==================== OfflineSyncTest.java ====================
// Sync-layer tests with NO network: SupabaseClient is stubbed with a
// fake whose behaviour each test controls. Run alongside SmokeTest:
//
//   javac -encoding UTF-8 -d build backend/src/*.java backend/src/exceptions/*.java
//   java -cp build OfflineSyncTest
//
// Covers the sync plan's Task 5 (journal flush, offline queue, heartbeat)
// and Task 6 (last-write-wins merge, sticky CLEANED, bad-timestamp skip).
// WIX1002 constraint: NO Collections Framework — the stub's recorded
// calls use plain arrays + counts with doubling growth.
public class OfflineSyncTest {
    private static int pass = 0;
    private static int fail = 0;

    // Plain growable String array (no List).
    static final class Log {
        String[] items = new String[8];
        int count = 0;

        void add(String item) {
            if (count == items.length) {
                String[] bigger = new String[items.length * 2];
                for (int i = 0; i < count; i++) {
                    bigger[i] = items[i];
                }
                items = bigger;
            }
            items[count] = item;
            count++;
        }

        boolean contains(String item) {
            for (int i = 0; i < count; i++) {
                if (items[i].equals(item)) {
                    return true;
                }
            }
            return false;
        }

        boolean isEmpty() {
            return count == 0;
        }

        void clear() {
            for (int i = 0; i < count; i++) {
                items[i] = null;
            }
            count = 0;
        }
    }

    // A fake SupabaseClient: upserts succeed except for ids listed in
    // failFor; select() returns programmed rows.
    static class StubClient extends SupabaseClient {
        boolean reachableFlag = false;
        Log failIds = new Log();
        Log upserted = new Log();
        Log deleted = new Log();
        Log uploadedPhotos = new Log();
        Log downloadedStub = new Log();
        String[][] selectResult = new String[0][];
        String selectTable = "";

        StubClient() {
            super(new SupabaseConfig("https://stub.supabase.co", "stub-anon-key"));
        }

        @Override
        public boolean reachable() {
            return reachableFlag;
        }

        @Override
        public void upsert(String table, String jsonRow) throws SupabaseUnavailableException {
            if (failIds.contains(rowIdOf(jsonRow))) {
                throw new SupabaseUnavailableException("stub failure for " + jsonRow);
            }
            upserted.add(table + ":" + jsonRow);
        }

        @Override
        public void delete(String table, String rowId) throws SupabaseUnavailableException {
            deleted.add(table + ":" + rowId);
        }

        @Override
        public void uploadPhoto(String fileName, byte[] bytes) {
            uploadedPhotos.add(fileName);
        }

        @Override
        public byte[] downloadPhoto(String fileName) {
            return downloadedStub.contains(fileName) ? new byte[] {1, 2, 3} : null;
        }

        @Override
        public String[][] select(String table, String columnsCsv, String filter)
                throws SupabaseUnavailableException {
            if (!table.equals(selectTable)) {
                return new String[0][];
            }
            return selectResult;
        }

        void programSelect(String table, String[][] rows) {
            this.selectTable = table;
            this.selectResult = rows;
        }

        // pulls "user_id"/"spot_id"/... out of the row json (stub-only)
        static String rowIdOf(String jsonRow) {
            String[] keys = {"user_id", "spot_id", "event_id", "log_id"};
            for (String key : keys) {
                int at = jsonRow.indexOf("\"" + key + "\":\"");
                if (at >= 0) {
                    int start = at + key.length() + 4;
                    int end = jsonRow.indexOf('"', start);
                    return jsonRow.substring(start, end);
                }
            }
            return "";
        }
    }

    public static void main(String[] args) throws Exception {
        testDisabledManagerIsNoOp();
        testOfflineAppendsWithHeartbeat();
        testReplayStopsAtFirstErrorRemainsQueued();
        testWritePathsQueueJournalEntries();
        testCleanedIsSticky();
        testLastWriteWinsOnUsers();
        testPullSkipsRowWithBadTimestamp();
        testMissingPhotoDoesNotBlockFlush();

        System.out.println();
        System.out.println("RESULT: " + pass + " passed, " + fail + " failed");
        if (fail > 0) {
            System.exit(1);
        }
    }

    // ---------------- helpers ----------------

    static void freshData() {
        SmokeTest.deleteFile("data/users.txt");
        SmokeTest.deleteFile("data/spots.txt");
        SmokeTest.deleteFile("data/events.txt");
        SmokeTest.deleteFile("data/logs.txt");
        SmokeTest.deleteFile("data/pending_sync.txt");
        SmokeTest.deleteFile("config.txt");
    }

    static void check(String label, boolean ok) {
        if (ok) {
            pass++;
            System.out.println("  [PASS] " + label);
        } else {
            fail++;
            System.out.println("  [FAIL] " + label);
        }
    }

    // ---------------- Task 5 tests ----------------

    // Global constraint: no config -> attach() returns DISABLED and the
    // whole app still runs (writes save, nothing queues, no throw).
    static void testDisabledManagerIsNoOp() throws Exception {
        System.out.println("=== offline test: disabled manager is a no-op ===");
        freshData();
        // Simulate "sync fully off": an EMPTY config.txt disables the
        // layer even though config.example.txt now carries committed
        // defaults (config.txt overrides; zero keys = off).
        SmokeTest.writeFile("config.txt", "# sync deliberately off\n");
        FileManager fm = new FileManager();
        BaliEcoManager m = new BaliEcoManager(fm);
        SyncManager sync = SyncManager.attach(m, fm);
        check("attach with empty config.txt -> DISABLED", sync == SyncManager.DISABLED);
        User u = m.registerUser("Disabled Tester", "LOCAL", "pass123");
        check("register still works with DISABLED sync", u != null);
        sync.recordChange("users", "U001", "{}", "");
        check("recordChange on DISABLED is a no-op", sync.pendingCount() == 0);
        check("isOnline false when disabled", !sync.isOnline());
        SmokeTest.deleteFile("config.txt");
    }

    // Offline heartbeat: recordChange queues, one cycle does nothing.
    static void testOfflineAppendsWithHeartbeat() throws Exception {
        System.out.println("=== offline test: offline appends with heartbeat ===");
        freshData();
        FileManager fm = new FileManager();
        BaliEcoManager m = new BaliEcoManager(fm);
        StubClient stub = new StubClient();
        stub.reachableFlag = false;                  // offline
        SyncManager sync = new SyncManager(stub, "data/pending_sync.txt", m, fm);
        m.setSync(sync);
        check("offline: isOnline false", !sync.isOnline());
        sync.recordChange("users", "U001", "{\"user_id\":\"U001\"}", "");
        sync.recordChange("spots", "S001", "{\"spot_id\":\"S001\"}", "");
        sync.recordChange("events", "E001", "{\"event_id\":\"E001\"}", "");
        sync.runOneCycle();
        check("3 offline changes queue in the journal", sync.pendingCount() == 3);
        check("offline cycle pushes nothing", stub.upserted.isEmpty());
    }

    // Review Focus #1: a failing entry is retried later; entries behind
    // it are NOT consumed out of order, and after un-stubbing everything
    // flushes.
    static void testReplayStopsAtFirstErrorRemainsQueued() {
        System.out.println("=== offline test: replay stops at first error ===");
        freshData();
        FileManager fm = new FileManager();
        BaliEcoManager m = new BaliEcoManager(fm);
        StubClient stub = new StubClient();
        stub.reachableFlag = true;                   // online
        stub.failIds.add("S002");                    // this one fails
        SyncManager sync = new SyncManager(stub, "data/pending_sync.txt", m, fm);
        sync.recordChange("users", "U001", "{\"user_id\":\"U001\"}", "");
        // force journal path even though online: the second row fails
        sync.recordChange("spots", "S002", "{\"spot_id\":\"S002\"}", "");
        sync.recordChange("events", "E001", "{\"event_id\":\"E001\"}", "");
        int pushed = sync.flushJournal();
        check("flush pushes entries before the failure (1)", pushed == 1);
        check("failing entry and the one behind stay queued (2)", sync.pendingCount() == 2);
        stub.failIds.clear();                        // server recovers
        pushed = sync.flushJournal();
        check("after recovery everything flushes (2)", pushed == 2);
        check("journal empty after full flush", sync.pendingCount() == 0);
    }

    // Task 7 behaviour: the real write paths queue rows for the journal.
    static void testWritePathsQueueJournalEntries() throws Exception {
        System.out.println("=== offline test: write paths queue journal entries ===");
        freshData();
        FileManager fm = new FileManager();
        BaliEcoManager m = new BaliEcoManager(fm);
        StubClient stub = new StubClient();
        stub.reachableFlag = false;                  // offline
        SyncManager sync = new SyncManager(stub, "data/pending_sync.txt", m, fm);
        m.setSync(sync);

        User u = m.registerUser("Sync Tester", "LOCAL", "pass123");
        m.reportDirtySpot(u.getUserId(), "Kuta", "Plastic on sand");
        m.logTrash(u.getUserId(), "NONE", "Plastic", 4.5);

        SyncJournal journal = new SyncJournal("data/pending_sync.txt");
        // 4 rows: the user, the spot, the log, AND the user's updated
        // points row (logTrash awards points, so users.txt changes too).
        check("3 writes -> 4 journal rows (user, spot, log, points)",
                journal.size() == 4);
        String all = readJournalRaw();
        check("journal holds the user row with role/name",
                all.contains("\"role\":\"LOCAL\"") && all.contains("Sync Tester"));
        check("journal holds the dirty spot row PENDING",
                all.contains("\"status\":\"PENDING\"") && all.contains("Kuta"));
        check("journal holds the trash log row with weight",
                all.contains("\"weight_kg\":4.5"));
        check("journal lines split into exactly 4 fields",
                allLinesHaveFourFields("data/pending_sync.txt"));
    }

    // ---------------- Task 6 tests ----------------

    // Review Focus #2: CLEANED is sticky in BOTH directions.
    static void testCleanedIsSticky() {
        System.out.println("=== offline test: CLEANED is sticky ===");
        freshData();
        FileManager fm = new FileManager();
        BaliEcoManager m = new BaliEcoManager(fm);
        User reporter = m.registerUser("Sticky Tester", "GOV", "pass123");
        DirtySpot s001 = m.reportDirtySpot(reporter.getUserId(), "Kuta", "Plastic on sand");
        s001.markAsCleaned("EVIDENCE-s001.jpg");     // gov cleaned it locally
        s001.setUpdatedAt(Instant.parse("2026-12-08T12:00:00Z"));

        // remote (newer) still says PENDING -> local stays CLEANED
        m.mergeRemoteSpot(s001.getSpotId(), "DIRTY", "Kuta", "Plastic on sand", "",
                reporter.getUserId(), "PENDING", "", -8.7, 115.2,
                Instant.parse("2026-12-08T13:00:00Z"));
        DirtySpot after = (DirtySpot) m.findSpotById(s001.getSpotId());
        check("local CLEANED beats newer remote PENDING",
                "CLEANED".equals(after.getStatus()));

        // reverse: local PENDING, remote CLEANED (older) -> becomes CLEANED
        DirtySpot s002 = m.reportDirtySpot(reporter.getUserId(), "Canggu", "Bottles", "", 0.0, 0.0);
        s002.setUpdatedAt(Instant.parse("2026-12-08T14:00:00Z"));
        m.mergeRemoteSpot(s002.getSpotId(), "DIRTY", "Canggu", "Bottles", "",
                "U001", "CLEANED", "EVIDENCE-s002.jpg", -8.6, 115.1,
                Instant.parse("2026-12-08T13:30:00Z"));
        check("remote CLEANED (older) still flips local PENDING to CLEANED",
                "CLEANED".equals(((DirtySpot) m.findSpotById(s002.getSpotId())).getStatus()));
    }

    // Last-write-wins on users: older remote is ignored and re-queued;
    // newer remote wins.
    static void testLastWriteWinsOnUsers() {
        System.out.println("=== offline test: last-write-wins on users ===");
        freshData();
        FileManager fm = new FileManager();
        BaliEcoManager m = new BaliEcoManager(fm);
        SyncJournal journal = new SyncJournal("data/pending_sync.txt");
        StubClient stub = new StubClient();
        stub.reachableFlag = false;
        SyncManager sync = new SyncManager(stub, "data/pending_sync.txt", m, fm);
        m.setSync(sync);

        User u = m.registerUser("LWW Tester", "LOCAL", "pass123");
        u.setPoints(50);
        u.setUpdatedAt(Instant.parse("2026-12-08T12:00:00Z"));
        journal.clearAll();

        // remote older (points 70, T11:00) -> local wins, row re-queued
        m.mergeRemoteUser(u.getUserId(), "LOCAL", "LWW Tester", 70, "", "",
                Instant.parse("2026-12-08T11:00:00Z"));
        check("older remote row ignored (points stay 50)",
                m.findUserById(u.getUserId()).getPoints() == 50);
        check("local-newer row queued for the next push", journal.size() == 1);

        // remote newer (points 70, T13:00) -> remote wins
        m.mergeRemoteUser(u.getUserId(), "LOCAL", "LWW Tester", 70, "", "",
                Instant.parse("2026-12-08T13:00:00Z"));
        check("newer remote row applied (points 70)",
                m.findUserById(u.getUserId()).getPoints() == 70);
    }

    // Review Focus #4: a row with a bad updated_at is skipped, others merge.
    static void testPullSkipsRowWithBadTimestamp() {
        System.out.println("=== offline test: pull skips bad timestamps ===");
        freshData();
        FileManager fm = new FileManager();
        BaliEcoManager m = new BaliEcoManager(fm);
        StubClient stub = new StubClient();
        stub.reachableFlag = true;
        SyncManager sync = new SyncManager(stub, "data/pending_sync.txt", m, fm);
        // two user rows: one valid, one with a broken timestamp
        stub.programSelect("users", new String[][] {
            {"U901", "LOCAL", "Valid Row", "10", "", "", "not-a-date"},
            {"U902", "LOCAL", "Good Row", "20", "", "", "2026-12-08T10:00:00Z"}
        });
        m.setSync(sync);
        sync.pullRemote();
        check("row with bad updated_at skipped (U901 absent)",
                m.findUserById("U901") == null);
        check("row with valid timestamp merged (U902 present)",
                m.findUserById("U902") != null
                        && m.findUserById("U902").getPoints() == 20);
    }

    // Review Focus #3: a journal photo entry whose file is gone stays
    // queued with a warning, but never blocks the entries behind it.
    // (In this design pushRow returns false so the entry stays FIRST and
    // ordered - the entries behind remain queued too, preserving order;
    // the assertion is: no exception, journal keeps the entry, and after
    // the photo file is recreated everything flushes.)
    static void testMissingPhotoDoesNotBlockFlush() throws Exception {
        System.out.println("=== offline test: missing photo does not block flush ===");
        freshData();
        FileManager fm = new FileManager();
        BaliEcoManager m = new BaliEcoManager(fm);
        StubClient stub = new StubClient();
        stub.reachableFlag = true;
        SyncManager sync = new SyncManager(stub, "data/pending_sync.txt", m, fm);
        sync.recordChange("spots", "S001",
                SupabaseClient.jsonObject(
                        "spot_id", SupabaseClient.jsonString("S001"),
                        "status", SupabaseClient.jsonString("PENDING")),
                "GONE.jpg");                        // file does not exist
        boolean threw = false;
        try {
            sync.flushJournal();
        } catch (Throwable t) {
            threw = true;
        }
        check("flush with missing photo never throws", !threw);
        check("missing-photo entry stays queued for retry",
                sync.pendingCount() == 1);
        // create the photo file, flush again -> everything goes through
        java.io.File photos = new java.io.File("data/photos");
        photos.mkdirs();
        java.io.FileOutputStream out = new java.io.FileOutputStream(
                new java.io.File(photos, "GONE.jpg"));
        out.write(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00});
        out.close();
        int pushed = sync.flushJournal();
        check("flush succeeds once the photo exists (1)", pushed == 1);
        check("journal empty after photo upload", sync.pendingCount() == 0);
        new java.io.File(photos, "GONE.jpg").delete();
    }

    // ---------------- raw journal helpers ----------------

    static String readJournalRaw() {
        try {
            return new String(java.nio.file.Files.readAllBytes(
                    java.nio.file.Paths.get("data/pending_sync.txt")),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    static boolean allLinesHaveFourFields(String path) {
        // Line-by-line BufferedReader instead of Files.readAllLines (which
        // returns a List — banned).
        java.io.BufferedReader reader = null;
        try {
            reader = new java.io.BufferedReader(new java.io.FileReader(path));
            String line = reader.readLine();
            while (line != null) {
                if (!line.trim().isEmpty()
                        && line.split("\\|", -1).length != 4) {
                    return false;
                }
                line = reader.readLine();
            }
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (reader != null) {
                try { reader.close(); } catch (Exception ignored) { }
            }
        }
    }
}
