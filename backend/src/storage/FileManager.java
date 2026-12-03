package storage;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.PrintWriter;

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
import service.BaliEcoManager;

// Pipe-delimited .txt persistence for data/. All parsing uses
// split("\\|", -1) so trailing empty fields (e.g. a pending dirty spot
// with no photo, or an event with no participants) never crash a reload.
public class FileManager {
    private static final String DATA_DIR = "data";

    public FileManager() {
        File dir = new File(DATA_DIR);
        if (!dir.exists()) {
            dir.mkdir();
        }
    }

    // Auto-load on startup. Missing files are tolerated (first run).
    public void loadAll(BaliEcoManager manager) {
        loadUsers(manager);
        loadSpots(manager);
        loadEvents(manager);
        loadLogs(manager);
    }

    private void loadUsers(BaliEcoManager manager) {
        File f = new File(DATA_DIR, "users.txt");
        if (!f.exists()) {
            return;
        }
        try {
            BufferedReader reader = new BufferedReader(new FileReader(f));
            String line = reader.readLine();
            while (line != null) {
                line = line.trim();
                if (!line.isEmpty()) {
                    String[] parts = line.split("\\|", -1);
                    if (parts.length >= 5) {
                        User user = createUser(parts[0], parts[1], parts[2],
                                Integer.parseInt(parts[3]));
                        if (user != null) {
                            manager.addLoadedUser(user);
                        }
                    }
                }
                line = reader.readLine();
            }
            reader.close();
        } catch (Exception e) {
            // corrupted line: keep what loaded so far, app still runs
            System.err.println("Warning: failed loading users.txt - " + e.getMessage());
        }
    }

    private User createUser(String role, String userId, String name, int points) {
        if ("LOCAL".equals(role)) {
            return new LocalVolunteer(userId, name, points);
        }
        if ("TOURIST".equals(role)) {
            return new TouristVolunteer(userId, name, points);
        }
        if ("ORGANIZER".equals(role)) {
            return new Organizer(userId, name, points);
        }
        if ("GOV".equals(role)) {
            return new GovEmployee(userId, name, points);
        }
        return null;
    }

    private void loadSpots(BaliEcoManager manager) {
        File f = new File(DATA_DIR, "spots.txt");
        if (!f.exists()) {
            return;
        }
        try {
            BufferedReader reader = new BufferedReader(new FileReader(f));
            String line = reader.readLine();
            while (line != null) {
                line = line.trim();
                if (!line.isEmpty()) {
                    String[] parts = line.split("\\|", -1);
                    if (parts.length >= 7) {
                        BaliSpot spot;
                        if ("BIN".equals(parts[0])) {
                            // BIN|SpotID|AreaName|Description|BinCategories|NONE
                            spot = new BinSpot(parts[1], parts[2], parts[3], parts[4]);
                        } else if ("DIRTY".equals(parts[0])) {
                            // DIRTY|SpotID|AreaName|Description|ReportedByUserID|Status|EvidencePhotoPath
                            String photo = parts[6];
                            if ("NONE".equals(photo)) {
                                photo = "";
                            }
                            spot = new DirtySpot(parts[1], parts[2], parts[3],
                                    parts[4], parts[5], photo);
                        } else {
                            spot = null;
                        }
                        if (spot != null) {
                            manager.addLoadedSpot(spot);
                        }
                    }
                }
                line = reader.readLine();
            }
            reader.close();
        } catch (Exception e) {
            System.err.println("Warning: failed loading spots.txt - " + e.getMessage());
        }
    }

    private void loadEvents(BaliEcoManager manager) {
        File f = new File(DATA_DIR, "events.txt");
        if (!f.exists()) {
            return;
        }
        try {
            BufferedReader reader = new BufferedReader(new FileReader(f));
            String line = reader.readLine();
            while (line != null) {
                line = line.trim();
                if (!line.isEmpty()) {
                    String[] parts = line.split("\\|", -1);
                    if (parts.length >= 7) {
                        // EventID|Title|Category|Date|MaxCap|ParticipantCount|P1,P2
                        CleanupEvent event = new CleanupEvent(parts[0], parts[1], parts[2],
                                parts[3], Integer.parseInt(parts[4]));
                        event.loadParticipants(parts[6]);
                        manager.addLoadedEvent(event);
                    }
                }
                line = reader.readLine();
            }
            reader.close();
        } catch (Exception e) {
            System.err.println("Warning: failed loading events.txt - " + e.getMessage());
        }
    }

    private void loadLogs(BaliEcoManager manager) {
        File f = new File(DATA_DIR, "logs.txt");
        if (!f.exists()) {
            return;
        }
        try {
            BufferedReader reader = new BufferedReader(new FileReader(f));
            String line = reader.readLine();
            while (line != null) {
                line = line.trim();
                if (!line.isEmpty()) {
                    String[] parts = line.split("\\|", -1);
                    if (parts.length >= 6) {
                        // LogID|UserID|EventID|TrashType|WeightKg|PointsEarned
                        manager.addLoadedLog(new TrashLog(parts[0], parts[1], parts[2],
                                parts[3], Double.parseDouble(parts[4]),
                                Integer.parseInt(parts[5])));
                    }
                }
                line = reader.readLine();
            }
            reader.close();
        } catch (Exception e) {
            System.err.println("Warning: failed loading logs.txt - " + e.getMessage());
        }
    }

    // users.txt: ROLE|UserID|Name|Points|Level
    public void saveUsers(BaliEcoManager manager) {
        PrintWriter writer = null;
        try {
            writer = new PrintWriter(new FileWriter(new File(DATA_DIR, "users.txt")));
            for (int i = 0; i < manager.getUserCount(); i++) {
                User u = manager.getUserAt(i);
                writer.println(u.getRole() + "|" + u.getUserId() + "|" + u.getName()
                        + "|" + u.getPoints() + "|" + u.getLevel());
            }
        } catch (Exception e) {
            System.err.println("Warning: failed saving users.txt - " + e.getMessage());
        } finally {
            if (writer != null) {
                writer.close();
            }
        }
    }

    // spots.txt: BIN|SpotID|Area|Desc|Bins|NONE or DIRTY|SpotID|Area|Desc|ReporterID|Status|PhotoPath
    public void saveSpots(BaliEcoManager manager) {
        PrintWriter writer = null;
        try {
            writer = new PrintWriter(new FileWriter(new File(DATA_DIR, "spots.txt")));
            for (int i = 0; i < manager.getSpotCount(); i++) {
                BaliSpot spot = manager.getSpotAt(i);
                if (spot instanceof BinSpot) {
                    BinSpot bin = (BinSpot) spot;
                    writer.println("BIN|" + bin.getSpotId() + "|" + bin.getAreaName()
                            + "|" + bin.getDescription() + "|" + bin.getBinCategories()
                            + "|NONE");
                } else if (spot instanceof DirtySpot) {
                    DirtySpot dirty = (DirtySpot) spot;
                    String photo = dirty.getEvidencePhotoPath();
                    if (photo == null || photo.isEmpty()) {
                        photo = "NONE";
                    }
                    writer.println("DIRTY|" + dirty.getSpotId() + "|" + dirty.getAreaName()
                            + "|" + dirty.getDescription() + "|" + dirty.getReportedByUserId()
                            + "|" + dirty.getStatus() + "|" + photo);
                }
            }
        } catch (Exception e) {
            System.err.println("Warning: failed saving spots.txt - " + e.getMessage());
        } finally {
            if (writer != null) {
                writer.close();
            }
        }
    }

    // events.txt: EventID|Title|Category|Date|MaxCap|ParticipantCount|P1,P2
    public void saveEvents(BaliEcoManager manager) {
        PrintWriter writer = null;
        try {
            writer = new PrintWriter(new FileWriter(new File(DATA_DIR, "events.txt")));
            for (int i = 0; i < manager.getEventCount(); i++) {
                CleanupEvent e = manager.getEventAt(i);
                writer.println(e.getEventId() + "|" + e.getTitle() + "|" + e.getCategory()
                        + "|" + e.getDate() + "|" + e.getMaxCap() + "|"
                        + e.getParticipantCount() + "|" + e.getParticipantListText());
            }
        } catch (Exception e) {
            System.err.println("Warning: failed saving events.txt - " + e.getMessage());
        } finally {
            if (writer != null) {
                writer.close();
            }
        }
    }

    // logs.txt: LogID|UserID|EventID|TrashType|WeightKg|PointsEarned
    public void saveLogs(BaliEcoManager manager) {
        PrintWriter writer = null;
        try {
            writer = new PrintWriter(new FileWriter(new File(DATA_DIR, "logs.txt")));
            for (int i = 0; i < manager.getLogCount(); i++) {
                TrashLog log = manager.getLogAt(i);
                writer.println(log.getLogId() + "|" + log.getUserId() + "|" + log.getEventId()
                        + "|" + log.getTrashType() + "|" + log.getWeightKg() + "|"
                        + log.getPointsEarned());
            }
        } catch (Exception e) {
            System.err.println("Warning: failed saving logs.txt - " + e.getMessage());
        } finally {
            if (writer != null) {
                writer.close();
            }
        }
    }

    // ai_log.txt: append every successful AI reply with timestamp and item.
    public void appendAiLog(String item, String reply) {
        PrintWriter writer = null;
        try {
            writer = new PrintWriter(new FileWriter(new File(DATA_DIR, "ai_log.txt"), true));
            writer.println(System.currentTimeMillis() + "|" + item + "|" + reply.replace("\n", " "));
        } catch (Exception e) {
            System.err.println("Warning: failed appending ai_log.txt - " + e.getMessage());
        } finally {
            if (writer != null) {
                writer.close();
            }
        }
    }

    public void writeSummaryReport(String reportText) {
        PrintWriter writer = null;
        try {
            writer = new PrintWriter(new FileWriter(new File(DATA_DIR, "cleanup_report.txt")));
            writer.println(reportText);
        } catch (Exception e) {
            System.err.println("Warning: failed writing cleanup_report.txt - " + e.getMessage());
        } finally {
            if (writer != null) {
                writer.close();
            }
        }
    }
}
