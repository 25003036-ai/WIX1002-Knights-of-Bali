import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;

import exceptions.AIServiceException;
import exceptions.DuplicateJoinException;
import exceptions.EventFullException;
import exceptions.InvalidTrashInputException;
import exceptions.MissingEvidenceException;
import exceptions.UnauthorizedAccessException;

// ==================== ApiServer.java ====================
// Written by Member 3 (AI, HTTP Bridge, CLI).
// The "front door" between the C# GUI and the Java backend.
// Uses Java's built-in com.sun.net.httpserver.HttpServer (no external JARs)
// on http://localhost:8080. Every endpoint is listed in API_CONTRACT.md.
//
// Response formats (plain text, UTF-8):
//   OK|field1|field2...                single-line success
//   line1\nline2...  or  EMPTY         list endpoints
//   ERROR|<ExceptionName>|<message>    rule broken / bad input
//   FALLBACK|<offline advice>          AI unavailable (AIServiceException)
//
// No Java Collections are used: query parameters are found with a plain
// for loop over a String[] produced by split().
public class ApiServer {
    public static final int PORT = 8080;

    private BaliEcoManager manager;
    private AIHelper aiHelper;
    private HttpServer server;

    public ApiServer(BaliEcoManager manager, AIHelper aiHelper) {
        this.manager = manager;
        this.aiHelper = aiHelper;
    }

    // Opens port 8080 and starts listening. Returns immediately; the server
    // keeps running on its own background thread.
    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", PORT), 0);
        server.createContext("/api/", new ApiHandler());
        // 4 worker threads: a slow /api/askAI call (up to ~38 s) must not
        // freeze the other GUI buttons. The plain arrays stay safe because
        // every non-AI request locks the manager (see ApiHandler.handle).
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();
        System.out.println("[ApiServer] Running at http://localhost:" + PORT + "/api/");
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
            System.out.println("[ApiServer] Stopped.");
        }
    }

    // ---------------------------------------------------------------
    // Single handler for every /api/... path. It reads the path, picks
    // the matching method with an if/else chain, and always replies.
    // ---------------------------------------------------------------
    private class ApiHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            String query = exchange.getRequestURI().getRawQuery();
            String response;
            try {
                if (path.equals("/api/askAI")) {
                    // The AI call can take seconds and does not touch the
                    // arrays, so it runs WITHOUT locking the manager and
                    // other requests are served by the other worker threads.
                    response = askAI(query);
                } else {
                    // ConsoleMenu runs on the main thread and uses the same
                    // manager, so both sides lock it before touching the arrays.
                    synchronized (manager) {
                        response = route(path, query);
                    }
                }
            } catch (IllegalArgumentException e) {
                // URLDecoder throws this for broken %-escapes like "%zz"
                response = error("InvalidInput", "Badly encoded request parameter");
            } catch (Exception e) {
                // Last safety net: the server must NEVER crash.
                response = error("ServerError", e.getClass().getSimpleName()
                        + ": " + e.getMessage());
            }
            System.out.println("[ApiServer] " + path + " -> " + firstLine(response));
            sendText(exchange, response);
        }
    }

    // Maps each endpoint path to its handler method.
    private String route(String path, String query) {
        if (path.equals("/api/login"))        return login(query);
        if (path.equals("/api/register"))     return register(query);
        if (path.equals("/api/leaderboard"))  return listOrEmpty(manager.getLeaderboard());
        if (path.equals("/api/spots"))        return listOrEmpty(manager.getAllSpotsText());
        if (path.equals("/api/addBin"))       return addBin(query);
        if (path.equals("/api/reportDirty"))  return reportDirty(query);
        if (path.equals("/api/cleanSpot"))    return cleanSpot(query);
        if (path.equals("/api/events"))       return listOrEmpty(manager.getEventsText());
        if (path.equals("/api/createEvent"))  return createEvent(query);
        if (path.equals("/api/joinEvent"))    return joinEvent(query);
        if (path.equals("/api/logTrash"))     return logTrash(query);
        if (path.equals("/api/pendingCount")) return pendingCount();
        if (path.equals("/api/report"))       return report(query);
        return error("NotFound", "Unknown endpoint " + path);
    }

    // ======================= endpoint methods =======================

    // GET /api/login?userId=U001
    private String login(String query) {
        String userId = id(query, "userId");
        User user = manager.findUserById(userId);
        if (user == null) {
            return error("NotFound", "User not found");
        }
        return "OK|" + user.getRole() + "|" + user.getUserId() + "|" + user.getName()
                + "|" + user.getPoints() + "|" + user.getLevel() + "|" + user.getBadgeName();
    }

    // GET /api/register?name=...&role=LOCAL
    private String register(String query) {
        String name = param(query, "name");
        String role = param(query, "role").toUpperCase();
        if (name.isEmpty()) {
            return error("InvalidInput", "Name is required");
        }
        if (!isValidRole(role)) {
            return error("InvalidInput", "Invalid role");
        }
        User user = manager.registerUser(name, role);
        if (user == null) {
            return error("InvalidInput", "Invalid role");
        }
        return "OK|" + user.getUserId() + "|Registered successfully";
    }

    // GET /api/addBin?userId=...&area=...&desc=...&bins=...
    private String addBin(String query) {
        String area = param(query, "area");
        String desc = param(query, "desc");
        if (area.isEmpty() || desc.isEmpty()) {
            return error("InvalidInput", "Area and description required");
        }
        try {
            BinSpot spot = manager.addBinSpot(id(query, "userId"), area, desc,
                    param(query, "bins"));
            return "OK|" + spot.getSpotId() + "|Bin spot added";
        } catch (UnauthorizedAccessException e) {
            return error("UnauthorizedAccessException", e.getMessage());
        }
    }

    // GET /api/reportDirty?userId=...&area=...&desc=...
    private String reportDirty(String query) {
        String userId = id(query, "userId");
        String area = param(query, "area");
        String desc = param(query, "desc");
        // Check each reason separately: the manager returns null for BOTH
        // blank input and an unknown user, so we tell them apart here.
        if (area.isEmpty() || desc.isEmpty()) {
            return error("InvalidInput", "Area and description required");
        }
        if (manager.findUserById(userId) == null) {
            return error("NotFound", "User not found");
        }
        DirtySpot spot = manager.reportDirtySpot(userId, area, desc);
        if (spot == null) {
            return error("InvalidInput", "Area and description required");
        }
        return "OK|" + spot.getSpotId() + "|Dirty spot reported";
    }

    // GET /api/cleanSpot?userId=...&spotId=...&photo=...
    private String cleanSpot(String query) {
        try {
            String result = manager.verifyDirtySpot(id(query, "userId"),
                    id(query, "spotId"), param(query, "photo"));
            if (result == null) {
                return error("NotFound", "Dirty spot not found");
            }
            return "OK|" + result;
        } catch (UnauthorizedAccessException e) {
            return error("UnauthorizedAccessException", e.getMessage());
        } catch (MissingEvidenceException e) {
            return error("MissingEvidenceException", e.getMessage());
        }
    }

    // GET /api/createEvent?userId=...&title=...&category=...&date=...&maxCap=20
    private String createEvent(String query) {
        int maxCap;
        try {
            maxCap = Integer.parseInt(param(query, "maxCap"));
        } catch (NumberFormatException e) {
            return error("InvalidInput", "Max capacity must be a whole number");
        }
        // Upper limit stops a huge number from creating a giant participant array.
        if (maxCap < 1 || maxCap > 500) {
            return error("InvalidInput", "Max capacity must be between 1 and 500");
        }
        try {
            CleanupEvent event = manager.createEvent(id(query, "userId"),
                    param(query, "title"), param(query, "category"),
                    param(query, "date"), maxCap);
            if (event == null) {
                return error("InvalidInput", "Title, category and date are required");
            }
            return "OK|" + event.getEventId() + "|Event created";
        } catch (UnauthorizedAccessException e) {
            return error("UnauthorizedAccessException", e.getMessage());
        }
    }

    // GET /api/joinEvent?userId=...&eventId=...
    private String joinEvent(String query) {
        try {
            String result = manager.joinEvent(id(query, "userId"), id(query, "eventId"));
            if (result == null) {
                return error("NotFound", "User or event not found");
            }
            return "OK|" + result;
        } catch (DuplicateJoinException e) {
            return error("DuplicateJoinException", e.getMessage());
        } catch (EventFullException e) {
            return error("EventFullException", e.getMessage());
        }
    }

    // GET /api/logTrash?userId=...&eventId=...&type=Plastic&weight=4.5
    private String logTrash(String query) {
        double weight;
        try {
            weight = Double.parseDouble(param(query, "weight"));
        } catch (NumberFormatException e) {
            return error("InvalidTrashInputException", "Weight must be a number");
        }
        // NaN / Infinity would slip past the manager's range check.
        if (Double.isNaN(weight) || Double.isInfinite(weight)) {
            return error("InvalidTrashInputException", "Weight must be > 0 and <= 500 kg");
        }
        String eventId = id(query, "eventId");
        if (eventId.isEmpty()) {
            eventId = "NONE";   // trash collected outside an event
        }
        try {
            String result = manager.logTrash(id(query, "userId"), eventId,
                    param(query, "type"), weight);
            if (result == null) {
                return error("NotFound", "User not found");
            }
            return "OK|" + result;   // OK|45|Level 2|Beach Guardian
        } catch (InvalidTrashInputException e) {
            return error("InvalidTrashInputException", e.getMessage());
        }
    }

    // GET /api/pendingCount  -> OK|3
    // Number of PENDING dirty spots, for the Government Employee alert banner.
    private String pendingCount() {
        int pending = 0;
        for (int i = 0; i < manager.getSpotCount(); i++) {
            BaliSpot spot = manager.getSpotAt(i);
            if (spot instanceof DirtySpot
                    && "PENDING".equals(((DirtySpot) spot).getStatus())) {
                pending++;
            }
        }
        return "OK|" + pending;
    }

    // GET /api/report?userId=U003  (Event Organizers only)
    // Writes data/cleanup_report.txt and returns each report line as a field:
    //   OK|Total trash collected: 24.5 kg|Cleaned spots: 1|Top volunteer: ...
    private String report(String query) {
        User user = manager.findUserById(id(query, "userId"));
        if (user == null || !user.getRole().equals("ORGANIZER")) {
            return error("UnauthorizedAccessException",
                    "Only Event Organizers can generate impact reports");
        }
        String text = manager.generateSummaryReport();
        return "OK|" + text.replace("|", "/").replace("\r", "").replace("\n", "|");
    }

    // GET /api/askAI?item=oily+banana+leaf
    private String askAI(String query) {
        String item = param(query, "item");
        if (item.isEmpty()) {
            return error("InvalidInput", "Please type a waste item to ask about");
        }
        try {
            String reply = aiHelper.ask(item);
            // A '|' inside the reply would break the C# split, so swap it out.
            return "OK|" + reply.replace("|", "/");
        } catch (AIServiceException e) {
            System.out.println("[ApiServer] AI offline: " + e.getMessage());
            return "FALLBACK|" + AIHelper.FALLBACK_MESSAGE;
        }
    }

    // ======================= helper methods =======================

    // Finds one query parameter by name and URL-decodes it.
    // Returns "" (never null) when it is missing, so callers can use isEmpty().
    // '|' and line breaks are replaced because they would corrupt the
    // pipe-delimited .txt files and the pipe-delimited replies.
    private String param(String query, String name) {
        if (query == null || query.isEmpty()) {
            return "";
        }
        String[] pairs = query.split("&");
        for (int i = 0; i < pairs.length; i++) {
            int eq = pairs[i].indexOf('=');
            String key = eq >= 0 ? pairs[i].substring(0, eq) : pairs[i];
            if (key.equals(name)) {
                String raw = eq >= 0 ? pairs[i].substring(eq + 1) : "";
                String value = URLDecoder.decode(raw, StandardCharsets.UTF_8);
                value = value.replace("|", "/").replace("\r", " ").replace("\n", " ");
                return value.trim();
            }
        }
        return "";
    }

    // IDs (U001, S002, E001) are always upper case, so "u001" typed in the
    // GUI still matches - same behaviour as the console menu.
    private String id(String query, String name) {
        return param(query, name).toUpperCase();
    }

    private boolean isValidRole(String role) {
        return role.equals("LOCAL") || role.equals("TOURIST")
                || role.equals("ORGANIZER") || role.equals("GOV");
    }

    // The manager returns "" for an empty list; the contract wants "EMPTY".
    private String listOrEmpty(String lines) {
        if (lines == null || lines.isEmpty()) {
            return "EMPTY";
        }
        return lines;
    }

    private String error(String name, String message) {
        String safe = message == null ? "Unknown error" : message.replace("|", "/");
        return "ERROR|" + name + "|" + safe;
    }

    private String firstLine(String text) {
        int nl = text.indexOf('\n');
        return nl >= 0 ? text.substring(0, nl) + " ..." : text;
    }

    // Writes the reply as UTF-8 plain text with HTTP 200. C# reads the body
    // and decides success/failure from the OK| / ERROR| / FALLBACK| prefix.
    private void sendText(HttpExchange exchange, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        OutputStream out = exchange.getResponseBody();
        out.write(bytes);
        out.close();
    }
}
