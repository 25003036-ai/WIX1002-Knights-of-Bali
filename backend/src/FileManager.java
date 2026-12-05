import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.PrintWriter;

// Pipe-delimited .txt persistence for data/, written by Member 2.
// All parsing uses split("\\|", -1) so trailing empty fields (e.g. a
// pending dirty spot with no photo, or an event with no participants)
// never crash a reload. Uses Member 1's model toFileString() writers.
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
        loadLines("users.txt", new LineHandler() {
            public void handle(String line, BaliEcoManager m) {
                String[] parts = line.split("\\|", -1);
                if (parts.length >= 5) {
                    // ROLE|UserID|Name|Points|Level
                    User user = createUser(parts[0], parts[1], parts[2],
                            Integer.parseInt(parts[3]));
                    if (user != null) {
                        m.addLoadedUser(user);
                    }
                }
            }
        }, manager);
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
        loadLines("spots.txt", new LineHandler() {
            public void handle(String line, BaliEcoManager m) {
                String[] parts = line.split("\\|", -1);
                if (parts.length >= 7) {
                    BaliSpot spot;
                    if ("BIN".equals(parts[0])) {
                        // BIN|SpotID|AreaName|Description|BinCategories|NONE
                        spot = new BinSpot(parts[1], parts[2], parts[3], parts[4]);
                    } else if ("DIRTY".equals(parts[0])) {
                        // DIRTY|SpotID|AreaName|Description|ReportedByUserID|Status|EvidencePhotoPath
                        spot = new DirtySpot(parts[1], parts[2], parts[3],
                                parts[4], parts[5], parts[6]);
                    } else {
                        spot = null;
                    }
                    if (spot != null) {
                        m.addLoadedSpot(spot);
                    }
                }
            }
        }, manager);
    }

    private void loadEvents(BaliEcoManager manager) {
        loadLines("events.txt", new LineHandler() {
            public void handle(String line, BaliEcoManager m) {
                String[] parts = line.split("\\|", -1);
                if (parts.length >= 7) {
                    // EventID|Title|Category|Date|MaxCap|ParticipantCount|P1,P2
                    CleanupEvent event = new CleanupEvent(parts[0], parts[1], parts[2],
                            parts[3], Integer.parseInt(parts[4]));
                    String csv = parts[6];
                    if (!"NONE".equals(csv) && !csv.isEmpty()) {
                        // rebuild the participant list from the comma-separated
                        // tail using addParticipant (kept in sync by case count)
                        String current = "";
                        for (int i = 0; i <= csv.length(); i++) {
                            if (i == csv.length() || csv.charAt(i) == ',') {
                                String id = current.trim();
                                if (!id.isEmpty()) {
                                    event.addParticipant(id);
                                }
                                current = "";
                            } else {
                                current += csv.charAt(i);
                            }
                        }
                    }
                    m.addLoadedEvent(event);
                }
            }
        }, manager);
    }

    private void loadLogs(BaliEcoManager manager) {
        loadLines("logs.txt", new LineHandler() {
            public void handle(String line, BaliEcoManager m) {
                String[] parts = line.split("\\|", -1);
                if (parts.length >= 6) {
                    // LogID|UserID|EventID|TrashType|WeightKg|PointsEarned
                    m.addLoadedLog(new TrashLog(parts[0], parts[1], parts[2],
                            parts[3], Double.parseDouble(parts[4]),
                            Integer.parseInt(parts[5])));
                }
            }
        }, manager);
    }

    // Reads one .txt file line by line, skipping blanks; a missing file is
    // a first run and a corrupted line only warns (app still runs).
    private void loadLines(String fileName, LineHandler handler, BaliEcoManager manager) {
        File f = new File(DATA_DIR, fileName);
        if (!f.exists()) {
            return;
        }
        try {
            BufferedReader reader = new BufferedReader(new FileReader(f));
            String line = reader.readLine();
            while (line != null) {
                line = line.trim();
                if (!line.isEmpty()) {
                    try {
                        handler.handle(line, manager);
                    } catch (RuntimeException e) {
                        System.err.println("Warning: skipping bad line in " + fileName
                                + " - " + e.getMessage());
                    }
                }
                line = reader.readLine();
            }
            reader.close();
        } catch (Exception e) {
            System.err.println("Warning: failed loading " + fileName + " - " + e.getMessage());
        }
    }

    // Callback so each loader stays small without java.util collections.
    interface LineHandler {
        void handle(String line, BaliEcoManager manager);
    }

    // users.txt: ROLE|UserID|Name|Points|Level (via Member 1's toFileString)
    public void saveUsers(BaliEcoManager manager) {
        saveLines("users.txt", new SaveHandler() {
            public String toLine(BaliEcoManager m, int i) {
                return m.getUserAt(i).toFileString();
            }
        }, manager.getUserCount(), manager);
    }

    // spots.txt: BIN|...|NONE or DIRTY|...|PhotoPath (via toFileString)
    public void saveSpots(BaliEcoManager manager) {
        saveLines("spots.txt", new SaveHandler() {
            public String toLine(BaliEcoManager m, int i) {
                return m.getSpotAt(i).toFileString();
            }
        }, manager.getSpotCount(), manager);
    }

    // events.txt: EventID|Title|Category|Date|MaxCap|Count|P1,P2
    public void saveEvents(BaliEcoManager manager) {
        saveLines("events.txt", new SaveHandler() {
            public String toLine(BaliEcoManager m, int i) {
                return m.getEventAt(i).toFileString();
            }
        }, manager.getEventCount(), manager);
    }

    // logs.txt: LogID|UserID|EventID|TrashType|WeightKg|PointsEarned
    public void saveLogs(BaliEcoManager manager) {
        saveLines("logs.txt", new SaveHandler() {
            public String toLine(BaliEcoManager m, int i) {
                return m.getLogAt(i).toFileString();
            }
        }, manager.getLogCount(), manager);
    }

    private interface SaveHandler {
        String toLine(BaliEcoManager manager, int index);
    }

    private void saveLines(String fileName, SaveHandler handler, int count,
            BaliEcoManager manager) {
        PrintWriter writer = null;
        try {
            writer = new PrintWriter(new FileWriter(new File(DATA_DIR, fileName)));
            for (int i = 0; i < count; i++) {
                writer.println(handler.toLine(manager, i));
            }
        } catch (Exception e) {
            System.err.println("Warning: failed saving " + fileName + " - " + e.getMessage());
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
