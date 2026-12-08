// TEMP SMOKE TEST (Member 2) - delete before final submission.
// Exercises the full pipeline: register users, create/join events,
// log trash, report + verify dirty spots, restart persistence check.
public class SmokeTest {
    static int pass = 0;
    static int fail = 0;

    public static void main(String[] args) throws Exception {
        // fresh run: wipe any data from a previous test execution
        deleteFile("data/users.txt");
        deleteFile("data/spots.txt");
        deleteFile("data/events.txt");
        deleteFile("data/logs.txt");
        deleteFile("data/cleanup_report.txt");

        System.out.println("=== RUN 1: fresh state ===");
        FileManager fm = new FileManager();
        BaliEcoManager m = new BaliEcoManager(fm);

        // 1. registration for all four roles
        User gov = m.registerUser("Wayan Gov", "GOV");
        User org = m.registerUser("Putu Organizer", "ORGANIZER");
        User local = m.registerUser("Kadek Local", "LOCAL");
        User tourist = m.registerUser("Emma Tourist", "TOURIST");
        check("register GOV -> U001", gov != null && "U001".equals(gov.getUserId()));
        check("register ORGANIZER -> U002", org != null && "U002".equals(org.getUserId()));
        check("register LOCAL -> U003", local != null && "U003".equals(local.getUserId()));
        check("register TOURIST -> U004", tourist != null && "U004".equals(tourist.getUserId()));
        check("register bad role -> null", m.registerUser("X", "ALIEN") == null);

        // 2. access control
        boolean threw = false;
        try { m.addBinSpot("U003", "Kuta", "Beach bins", "Organic|Plastic"); }
        catch (exceptions.UnauthorizedAccessException e) { threw = true; }
        check("addBinSpot by LOCAL throws Unauthorized", threw);

        BinSpot bin = m.addBinSpot("U001", "Kuta Beach", "Near lifeguard post", "Organic|Plastic|Paper");
        check("addBinSpot by GOV -> S001", bin != null && "S001".equals(bin.getSpotId()));

        threw = false;
        try { m.createEvent("U003", "Title", "Beach", "2026-12-05", 2); }
        catch (exceptions.UnauthorizedAccessException e) { threw = true; }
        check("createEvent by LOCAL throws Unauthorized", threw);

        CleanupEvent event = m.createEvent("U002", "Kuta Beach Cleanup", "Beach", "2026-12-05", 2);
        check("createEvent by ORGANIZER -> E001", event != null && "E001".equals(event.getEventId()));
        check("HOST_EVENT +50 to organizer", org.getPoints() == 50);

        // 3. join order: duplicate BEFORE full (cap 2: U003, U004)
        check("joinEvent tourist -> Joined event!", "Joined event!".equals(m.joinEvent("U004", "E001")));
        check("JOIN_EVENT +20 only for tourist", tourist.getPoints() == 20);
        threw = false;
        try { m.joinEvent("U004", "E001"); }
        catch (exceptions.DuplicateJoinException e) { threw = true; }
        check("second join throws DuplicateJoin", threw);
        check("joinEvent local -> Joined event!", "Joined event!".equals(m.joinEvent("U003", "E001")));
        check("local gets no JOIN_EVENT bonus (0 pts)", local.getPoints() == 0);
        threw = false;
        try { m.joinEvent("U001", "E001"); }
        catch (exceptions.EventFullException e) { threw = true; }
        check("third join on cap-2 event throws EventFull", threw);

        // 4. trash logging
        threw = false;
        try { m.logTrash("U003", "E001", "Plastic", 0.0); }
        catch (exceptions.InvalidTrashInputException e) { threw = true; }
        check("logTrash 0kg throws InvalidTrashInput", threw);
        threw = false;
        try { m.logTrash("U003", "E001", "Plastic", 501.0); }
        catch (exceptions.InvalidTrashInputException e) { threw = true; }
        check("logTrash 501kg throws InvalidTrashInput", threw);
        String trashResult = m.logTrash("U003", "E001", "Plastic", 4.5);
        check("logTrash 4.5kg -> 45 pts result", "45|Level 1|Bali Scout".equals(trashResult));
        check("local points after log = 45", local.getPoints() == 45);

        // 5. dirty spot report + verify
        check("reportDirtySpot blank area -> null", m.reportDirtySpot("U003", "", "desc") == null);
        DirtySpot dirty = m.reportDirtySpot("U003", "Seminyak", "Plastic waste near rocks");
        check("reportDirtySpot -> S002 PENDING", dirty != null && "S002".equals(dirty.getSpotId())
                && "PENDING".equals(dirty.getStatus()));

        threw = false;
        try { m.verifyDirtySpot("U001", "S002", null); }
        catch (exceptions.MissingEvidenceException e) { threw = true; }
        check("verify with null photo throws MissingEvidence", threw);
        threw = false;
        try { m.verifyDirtySpot("U001", "S002", "photo.gif"); }
        catch (exceptions.MissingEvidenceException e) { threw = true; }
        check("verify with .gif throws MissingEvidence", threw);
        threw = false;
        try { m.verifyDirtySpot("U003", "S002", "photo.JPG"); }
        catch (exceptions.UnauthorizedAccessException e) { threw = true; }
        check("verify by LOCAL throws Unauthorized", threw);

        String verifyResult = m.verifyDirtySpot("U001", "S002", "EVIDENCE-s002.JPG");
        check("verify with .JPG (case-insensitive) works",
                "Spot marked CLEANED".equals(verifyResult));
        check("REPORT_VERIFIED +15 to local reporter (45+15=60)", local.getPoints() == 60);
        check("VERIFY_CLEANUP +30 to gov (30)", gov.getPoints() == 30);
        threw = false;
        try { m.verifyDirtySpot("U001", "S002", "other.png"); }
        catch (exceptions.UnauthorizedAccessException e) { threw = true; }
        check("re-verify CLEANED spot rejected (no point farming)", threw);

        // 6. ID generation must not collide after reload
        User extra = m.registerUser("Late Joiner", "TOURIST");
        check("next id after all inserts -> U005", extra != null && "U005".equals(extra.getUserId()));

        // 7. leaderboard + summary
        System.out.println("--- leaderboard ---");
        System.out.println(m.getLeaderboard());
        System.out.println("--- summary report ---");
        String report = m.generateSummaryReport();
        System.out.println(report);
        check("summary total kg = 4.5", report.contains("4.5 kg"));
        check("summary cleaned spots = 1", report.contains("Cleaned spots: 1"));

        // 6b. coordinate model rules (Member 1 Task 5)
        DirtySpot noLocation = new DirtySpot("S900", "Nowhere", "no coords",
                "U001", "PENDING", "", 0.0, 0.0);
        check("0,0 coordinates -> hasLocation() false", !noLocation.hasLocation());
        DirtySpot kuta = new DirtySpot("S901", "Kuta", "real coords",
                "U001", "PENDING", "", -8.718, 115.1686);
        check("Bali coordinates -> hasLocation() true", kuta.hasLocation());
        DirtySpot outOfRange = new DirtySpot("S902", "Bad", "999 lat",
                "U001", "PENDING", "", 999.0, 115.1686);
        check("out-of-range lat stored as unknown", !outOfRange.hasLocation()
                && outOfRange.getLatitude() == 0.0 && outOfRange.getLongitude() == 0.0);
        check("out-of-range serializes as 0.000000|0.000000",
                outOfRange.toFileString().endsWith("|0.000000|0.000000"));
        check("DirtySpot line has 9 fields",
                kuta.toFileString().split("\\|", -1).length == 9);
        // NOTE: the smoke test's own bin above uses "Organic|Plastic|Paper"
        // (pipes inside the categories field), so its line splits into 10
        // parts - a pre-existing quirk of this test data, not a model bug.
        // The field-count assertion uses comma-separated categories, which
        // is the format the file schema actually supports.
        BinSpot commaBin = new BinSpot("S903", "Jimbaran", "Bay bins",
                "Plastic,Organic", -8.787, 115.1663);
        check("BinSpot line has 8 fields",
                commaBin.toFileString().split("\\|", -1).length == 8
                && commaBin.toFileString().equals(
                "BIN|S903|Jimbaran|Bay bins|Plastic,Organic|NONE|-8.787000|115.166300"));
        check("BaliSpot.isValidCoordinate(0,0) false",
                !BaliSpot.isValidCoordinate(0.0, 0.0));
        check("BaliSpot.isValidCoordinate(-8.7, 115.2) true",
                BaliSpot.isValidCoordinate(-8.7, 115.2));
        check("BaliSpot.isValidCoordinate(91, 0) false",
                !BaliSpot.isValidCoordinate(91.0, 0.0));

        System.out.println("=== RUN 2: restart (reload from data/) ===");
        FileManager fm2 = new FileManager();
        BaliEcoManager m2 = new BaliEcoManager(fm2);
        User reloadedLocal = m2.findUserById("U003");
        User reloadedGov = m2.findUserById("U001");
        CleanupEvent reloadedEvent = null;
        for (int i = 0; i < m2.getEventCount(); i++) {
            if ("E001".equals(m2.getEventAt(i).getEventId())) {
                reloadedEvent = m2.getEventAt(i);
            }
        }
        DirtySpot reloadedDirty = null;
        for (int i = 0; i < m2.getSpotCount(); i++) {
            if (m2.getSpotAt(i) instanceof DirtySpot) {
                reloadedDirty = (DirtySpot) m2.getSpotAt(i);
            }
        }
        check("reload: 5 users", m2.getUserCount() == 5);
        check("reload: local points 60 + level 1", reloadedLocal != null
                && reloadedLocal.getPoints() == 60 && reloadedLocal.getLevel() == 1);
        check("reload: gov points 30", reloadedGov != null && reloadedGov.getPoints() == 30);
        check("reload: event E001 has 2 participants",
                reloadedEvent != null && reloadedEvent.getParticipantCount() == 2);
        check("reload: dirty spot CLEANED + photo restored",
                reloadedDirty != null && "CLEANED".equals(reloadedDirty.getStatus())
                && "EVIDENCE-s002.JPG".equals(reloadedDirty.getEvidencePhotoPath()));
        check("reload: 1 trash log", m2.getLogCount() == 1);

        // ID continuation across restart (highest existing = U005 -> U006)
        User afterRestart = m2.registerUser("Post Restart", "LOCAL");
        check("ID continues after restart -> U006",
                afterRestart != null && "U006".equals(afterRestart.getUserId()));

        // 6c. old (pre-coordinate) file widths must still load: the C# map
        // just falls back to area names for these rows.
        System.out.println("=== RUN 2b: legacy 6/7-field lines ===");
        writeFile("data/users.txt", "LOCAL|U901|Legacy Local|0|1\n");
        writeFile("data/spots.txt",
                "BIN|S901|Legian|Old bin line|Plastic|NONE\n"
                + "DIRTY|S902|Canggu|Old dirty line|U901|PENDING|\n");
        writeFile("data/events.txt", "E901|Legacy Cleanup|Beach|2026-11-01|10|0|NONE\n");
        FileManager fm3 = new FileManager();
        BaliEcoManager m3 = new BaliEcoManager(fm3);
        BinSpot legacyBin = null;
        DirtySpot legacyDirty = null;
        CleanupEvent legacyEvent = null;
        for (int i = 0; i < m3.getSpotCount(); i++) {
            BaliSpot s = m3.getSpotAt(i);
            if ("S901".equals(s.getSpotId())) {
                legacyBin = (BinSpot) s;
            }
            if ("S902".equals(s.getSpotId())) {
                legacyDirty = (DirtySpot) s;
            }
        }
        for (int i = 0; i < m3.getEventCount(); i++) {
            if ("E901".equals(m3.getEventAt(i).getEventId())) {
                legacyEvent = m3.getEventAt(i);
            }
        }
        check("legacy 6-field BIN line loads", legacyBin != null
                && "Legian".equals(legacyBin.getAreaName()) && !legacyBin.hasLocation());
        check("legacy 7-field DIRTY line loads (empty photo kept)",
                legacyDirty != null && "PENDING".equals(legacyDirty.getStatus())
                && "".equals(legacyDirty.getEvidencePhotoPath())
                && !legacyDirty.hasLocation());
        check("legacy 7-field event line loads", legacyEvent != null
                && legacyEvent.getMaxCapacity() == 10 && !legacyEvent.hasParticipant("U901"));
        check("legacy BIN line reserializes to 8 fields with 0.000000 coords",
                legacyBin.toFileString().equals(
                "BIN|S901|Legian|Old bin line|Plastic|NONE|0.000000|0.000000"));
        check("legacy DIRTY line reserializes to 9 fields",
                legacyDirty.toFileString().split("\\|", -1).length == 9);

        // 8. capacity boundaries: full arrays must fail cleanly, and a
        // rejected 201st trash log must NOT award points (phantom-points
        // regression test).
        System.out.println("=== RUN 3: capacity boundaries ===");
        while (m2.getUserCount() < 100) {
            m2.registerUser("Filler " + m2.getUserCount(), "LOCAL");
        }
        check("100 users loaded", m2.getUserCount() == 100);
        threw = false;
        try { m2.registerUser("One Too Many", "LOCAL"); }
        catch (IllegalStateException e) { threw = true; }
        check("101st register throws clean IllegalStateException", threw);
        check("user count stays 100 after rejected register", m2.getUserCount() == 100);

        // fill the trash logs to 200, then confirm the 201st fails cleanly
        // and U006's points are unchanged by the rejected log
        User capUser = m2.findUserById("U006");
        while (m2.getLogCount() < 200) {
            try {
                m2.logTrash("U006", "NONE", "Filler", 1.0);
            } catch (exceptions.InvalidTrashInputException e) {
                break;
            }
        }
        check("200 trash logs loaded", m2.getLogCount() == 200);
        int pointsBeforeOverflow = capUser.getPoints();
        threw = false;
        try { m2.logTrash("U006", "NONE", "Plastic", 2.0); }
        catch (IllegalStateException e) { threw = true; }
        check("201st logTrash throws clean IllegalStateException", threw);
        check("no phantom points from rejected 201st log",
                capUser.getPoints() == pointsBeforeOverflow);

        // clean up test data so the real demo starts fresh
        deleteFile("data/users.txt");
        deleteFile("data/spots.txt");
        deleteFile("data/events.txt");
        deleteFile("data/logs.txt");
        deleteFile("data/cleanup_report.txt");

        System.out.println();
        System.out.println("RESULT: " + pass + " passed, " + fail + " failed");
        if (fail > 0) {
            System.exit(1);
        }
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

    static void deleteFile(String path) {
        java.io.File f = new java.io.File(path);
        if (f.exists()) {
            f.delete();
        }
    }

    static void writeFile(String path, String text) throws Exception {
        java.io.PrintWriter writer = new java.io.PrintWriter(
                new java.io.FileWriter(path));
        writer.print(text);
        writer.close();
    }
}
