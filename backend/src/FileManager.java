import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

// Pipe-delimited .txt persistence for data/, written by Member 2.
// All parsing uses split("\\|", -1) so trailing empty fields (e.g. a
// pending dirty spot with no photo, or an event with no participants)
// never crash a reload. Uses Member 1's model toFileString() writers.
// Saves are atomic (write to .tmp, then rename over the target) and are
// verified with checkError(), so a failed save can never pass silently.
public class FileManager {
    private static final String DATA_DIR = "data";

    public FileManager() {
        File dir = new File(DATA_DIR);
        if (!dir.exists() && !dir.mkdir()) {
            System.err.println("WARNING: could not create " + DATA_DIR
                    + "/ - saves will fail until it exists.");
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
                BaliSpot spot = null;
                if ("BIN".equals(parts[0]) && parts.length >= 6) {
                    // BIN|SpotID|AreaName|Description|BinCategories|NONE[|Lat|Lng]
                    // Tolerates both old 6-field and new 8-field lines:
                    // missing coordinates mean "unknown location" (0,0).
                    spot = new BinSpot(parts[1], parts[2], parts[3], parts[4],
                            partAsCoordinate(parts, 6), partAsCoordinate(parts, 7));
                } else if ("DIRTY".equals(parts[0]) && parts.length >= 7) {
                    // DIRTY|SpotID|AreaName|Description|ReportedByUserID|Status|PhotoFileName[|Lat|Lng]
                    // Tolerates both old 7-field and new 9-field lines.
                    spot = new DirtySpot(parts[1], parts[2], parts[3],
                            parts[4], parts[5], parts[6],
                            partAsCoordinate(parts, 7), partAsCoordinate(parts, 8));
                }
                if (spot != null) {
                    m.addLoadedSpot(spot);
                }
            }
        }, manager);
    }

    // Reads parts[index] as a coordinate, returning 0.0 (= unknown
    // location) when the field is absent (old file width) or not a number.
    private double partAsCoordinate(String[] parts, int index) {
        if (index >= parts.length) {
            return 0.0;
        }
        try {
            return Double.parseDouble(parts[index]);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private void loadEvents(BaliEcoManager manager) {
        loadLines("events.txt", new LineHandler() {
            public void handle(String line, BaliEcoManager m) {
                String[] parts = line.split("\\|", -1);
                if (parts.length >= 7) {
                    // EventID|Title|Category|Date|MaxCap|ParticipantCount|P1,P2[|Lat|Lng]
                    // Tolerates both old 7-field and new 9-field lines.
                    CleanupEvent event = new CleanupEvent(parts[0], parts[1], parts[2],
                            parts[3], Integer.parseInt(parts[4]),
                            partAsCoordinate(parts, 7), partAsCoordinate(parts, 8));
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
            BufferedReader reader = new BufferedReader(new InputStreamReader(
                    new FileInputStream(f), StandardCharsets.UTF_8));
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

    // Atomic save: write to <file>.tmp, flush + checkError() to detect real
    // write failures, then rename over the target. A crash mid-write can
    // only leave the .tmp orphaned, never a truncated data file.
    private void saveLines(String fileName, SaveHandler handler, int count,
            BaliEcoManager manager) {
        File target = new File(DATA_DIR, fileName);
        File tmp = new File(DATA_DIR, fileName + ".tmp");
        PrintWriter writer = null;
        try {
            writer = new PrintWriter(new OutputStreamWriter(
                    new FileOutputStream(tmp), StandardCharsets.UTF_8));
            for (int i = 0; i < count; i++) {
                writer.println(handler.toLine(manager, i));
            }
            writer.flush();
            if (writer.checkError()) {
                throw new IOException("write error (disk full or file locked?)");
            }
            writer.close();
            writer = null;
            // File.renameTo fails on Windows when the target exists, so the
            // atomic swap uses Files.move with REPLACE_EXISTING instead.
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            System.err.println("WARNING: " + fileName + " may not have been saved - "
                    + e.getMessage() + ". Your change is in memory only.");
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
            Writer out = new OutputStreamWriter(
                    new FileOutputStream(new File(DATA_DIR, "ai_log.txt"), true),
                    StandardCharsets.UTF_8);
            writer = new PrintWriter(out);
            writer.println(System.currentTimeMillis() + "|" + item + "|" + reply.replace("\n", " "));
            writer.flush();
            if (writer.checkError()) {
                System.err.println("WARNING: ai_log.txt append failed (disk full or locked?).");
            }
        } catch (Exception e) {
            System.err.println("Warning: failed appending ai_log.txt - " + e.getMessage());
        } finally {
            if (writer != null) {
                writer.close();
            }
        }
    }

    public void writeSummaryReport(String reportText) {
        File target = new File(DATA_DIR, "cleanup_report.txt");
        File tmp = new File(DATA_DIR, "cleanup_report.txt.tmp");
        PrintWriter writer = null;
        try {
            writer = new PrintWriter(new OutputStreamWriter(
                    new FileOutputStream(tmp), StandardCharsets.UTF_8));
            writer.println(reportText);
            writer.flush();
            if (writer.checkError()) {
                throw new IOException("write error (disk full or file locked?)");
            }
            writer.close();
            writer = null;
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            System.err.println("WARNING: cleanup_report.txt may not have been saved - "
                    + e.getMessage());
        } finally {
            if (writer != null) {
                writer.close();
            }
        }
    }
}
