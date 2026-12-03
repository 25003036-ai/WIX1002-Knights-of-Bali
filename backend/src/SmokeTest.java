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
        storage.FileManager fm = new storage.FileManager();
        service.BaliEcoManager m = new service.BaliEcoManager(fm);

        // 1. registration for all four roles
        model.User gov = m.registerUser("Wayan Gov", "GOV");
        model.User org = m.registerUser("Putu Organizer", "ORGANIZER");
        model.User local = m.registerUser("Kadek Local", "LOCAL");
        model.User tourist = m.registerUser("Emma Tourist", "TOURIST");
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

        model.BinSpot bin = m.addBinSpot("U001", "Kuta Beach", "Near lifeguard post", "Organic|Plastic|Paper");
        check("addBinSpot by GOV -> S001", bin != null && "S001".equals(bin.getSpotId()));

        threw = false;
        try { m.createEvent("U003", "Title", "Beach", "2026-12-05", 2); }
        catch (exceptions.UnauthorizedAccessException e) { threw = true; }
        check("createEvent by LOCAL throws Unauthorized", threw);

        model.CleanupEvent event = m.createEvent("U002", "Kuta Beach Cleanup", "Beach", "2026-12-05", 2);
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
        model.DirtySpot dirty = m.reportDirtySpot("U003", "Seminyak", "Plastic waste near rocks");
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
        model.User extra = m.registerUser("Late Joiner", "TOURIST");
        check("next id after all inserts -> U005", extra != null && "U005".equals(extra.getUserId()));

        // 7. leaderboard + summary
        System.out.println("--- leaderboard ---");
        System.out.println(m.getLeaderboard());
        System.out.println("--- summary report ---");
        String report = m.generateSummaryReport();
        System.out.println(report);
        check("summary total kg = 4.5", report.contains("4.5 kg"));
        check("summary cleaned spots = 1", report.contains("Cleaned spots: 1"));

        System.out.println("=== RUN 2: restart (reload from data/) ===");
        storage.FileManager fm2 = new storage.FileManager();
        service.BaliEcoManager m2 = new service.BaliEcoManager(fm2);
        model.User reloadedLocal = m2.findUserById("U003");
        model.User reloadedGov = m2.findUserById("U001");
        model.CleanupEvent reloadedEvent = null;
        for (int i = 0; i < m2.getEventCount(); i++) {
            if ("E001".equals(m2.getEventAt(i).getEventId())) {
                reloadedEvent = m2.getEventAt(i);
            }
        }
        model.DirtySpot reloadedDirty = null;
        for (int i = 0; i < m2.getSpotCount(); i++) {
            if (m2.getSpotAt(i) instanceof model.DirtySpot) {
                reloadedDirty = (model.DirtySpot) m2.getSpotAt(i);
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
        model.User afterRestart = m2.registerUser("Post Restart", "LOCAL");
        check("ID continues after restart -> U006",
                afterRestart != null && "U006".equals(afterRestart.getUserId()));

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
}
