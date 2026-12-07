import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import exceptions.AIServiceException;

// ==================== AIHelper.java ====================
// Written by Member 3 (AI, HTTP Bridge, CLI).
// The ONLY class that talks to the AI: ILMU, Malaysia's own large language
// model by YTL AI Labs (OpenAI-style chat completions API).
//   1. Reads API_KEY (and optional MODEL) from config.txt  -> never hardcoded
//   2. Builds the JSON request with plain String concatenation
//   3. Sends an HTTP POST with java.net.HttpURLConnection
//   4. Extracts the answer text with indexOf() / substring()  -> no JSON library
//   5. Appends every reply shown to a user into data/ai_log.txt
// Any problem (no config.txt, no key, no internet, HTTP error, unexpected
// reply) becomes an AIServiceException. Callers catch it and show
// FALLBACK_MESSAGE, so the rest of the app keeps working offline.
public class AIHelper {

    private static final String CONFIG_FILE = "config.txt";
    private static final String API_URL = "https://api.ilmu.ai/v1/chat/completions";
    private static final String DEFAULT_MODEL = "ilmu-mini-v3.3";
    private static final int CONNECT_TIMEOUT_MS = 8000;   // 8 s to reach the server
    private static final int READ_TIMEOUT_MS = 30000;     // 30 s to receive the answer

    // Offline Bali waste-sorting advice shown whenever the AI is unavailable.
    public static final String FALLBACK_MESSAGE =
            "AI Sorter is currently offline. General Bali Rule: "
            + "Organic waste (food, banana leaves, canang sari offerings) -> green Organic bin. "
            + "Clean plastic bottles, cans and paper -> yellow Recyclable bin. "
            + "Oily or mixed wrappers, tissues -> General waste bin. "
            + "Batteries, lamps and electronics are hazardous -> never put them in normal bins; "
            + "bring them to a DLHK collection point.";

    private FileManager fileManager;

    public AIHelper(FileManager fileManager) {
        this.fileManager = fileManager;
    }

    // Asks the AI how to dispose of one waste item in Bali.
    // Returns plain-text sorting steps, or throws AIServiceException.
    public String ask(String prompt) throws AIServiceException {
        if (prompt == null || prompt.trim().isEmpty()) {
            throw new AIServiceException("Empty question");
        }
        // One clean line: newlines and '|' would break the ai_log.txt format.
        String item = prompt.replace("\r", " ").replace("\n", " ").replace("|", "/").trim();

        // Step 1: read the key + model from config.txt
        String apiKey = readConfigValue("API_KEY");
        if (apiKey == null || apiKey.isEmpty() || apiKey.equals("PASTE_YOUR_KEY_HERE")) {
            throw new AIServiceException("No API_KEY in " + CONFIG_FILE);
        }
        String model = readConfigValue("MODEL");
        if (model == null || model.isEmpty()) {
            model = DEFAULT_MODEL;
        }

        // Step 2: build the JSON body by String concatenation, e.g.
        // {"model":"ilmu-mini-v3.3","messages":[{"role":"user","content":"..."}]}
        String requestJson = "{\"model\":\"" + escapeJson(model) + "\","
                + "\"messages\":[{\"role\":\"user\",\"content\":\""
                + escapeJson(buildPrompt(item)) + "\"}]}";

        // Step 3: send it and read the raw JSON reply
        String responseJson = sendPost(apiKey, requestJson);

        // Step 4: pull the answer text out of the JSON, which looks like
        // {"choices":[{"message":{"role":"assistant","content":"1. ..."}}]}
        String reply;
        try {
            reply = extractReplyText(responseJson);
        } catch (RuntimeException e) {     // e.g. a broken \\u escape
            throw new AIServiceException("Could not read AI reply", e);
        }
        if (reply == null || reply.trim().isEmpty()) {
            throw new AIServiceException("AI reply did not contain any text");
        }
        reply = reply.trim();

        // Step 5: log every reply that will be shown to the user
        fileManager.appendAiLog(item, reply);
        return reply;
    }

    // The instruction sent to the AI. Asking for plain text (no markdown)
    // keeps the answer readable in both the console and the C# RichTextBox.
    private String buildPrompt(String item) {
        return "You are the AI Waste Sorter of 'Knights of Bali', an app that keeps "
                + "Bali's beaches and streets clean. A user in Bali asks how to dispose of: \""
                + item + "\". "
                + "Reply in plain text only (no markdown, no asterisks, no '|' character). "
                + "Give at most 5 short numbered steps: which bin it goes in "
                + "(Organic, Recyclable/Plastic, General, or Hazardous drop-off), "
                + "how to prepare it (rinse, separate parts, drain oil), "
                + "and one Bali-specific tip. Keep it under 120 words.";
    }

    // ---------------- config.txt ----------------

    // Reads a line like  KEY=value  from config.txt.
    // Returns null if the file or the key does not exist.
    private String readConfigValue(String key) throws AIServiceException {
        File file = new File(CONFIG_FILE);
        if (!file.exists()) {
            throw new AIServiceException(CONFIG_FILE + " not found (copy config.example.txt)");
        }
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new FileReader(file));
            String line = reader.readLine();
            while (line != null) {
                line = line.trim();
                if (line.startsWith(key + "=")) {
                    return line.substring(key.length() + 1).trim();
                }
                line = reader.readLine();
            }
            return null;
        } catch (Exception e) {
            throw new AIServiceException("Cannot read " + CONFIG_FILE, e);
        } finally {
            if (reader != null) {
                try { reader.close(); } catch (Exception ignored) { }
            }
        }
    }

    // ---------------- HTTP ----------------

    // POSTs the JSON body and returns the response body as text.
    // The key goes in a request header, not the URL, so it never appears in logs.
    private String sendPost(String apiKey, String body)
            throws AIServiceException {
        HttpURLConnection conn = null;
        try {
            URL url = java.net.URI.create(API_URL).toURL();
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("Authorization", "Bearer " + apiKey);
            conn.setDoOutput(true);

            OutputStream out = conn.getOutputStream();
            out.write(body.getBytes(StandardCharsets.UTF_8));
            out.close();

            int status = conn.getResponseCode();
            if (status != 200) {
                String errorBody = readStream(conn.getErrorStream());
                throw new AIServiceException("AI server returned HTTP " + status
                        + " " + shorten(errorBody));
            }
            return readStream(conn.getInputStream());
        } catch (AIServiceException e) {
            throw e;
        } catch (Exception e) {
            // UnknownHostException (no internet), SocketTimeoutException, etc.
            throw new AIServiceException("Network problem: "
                    + e.getClass().getSimpleName(), e);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private String readStream(InputStream stream) throws java.io.IOException {
        if (stream == null) {
            return "";
        }
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8));
        String result = "";
        String line = reader.readLine();
        while (line != null) {
            result += line + "\n";
            line = reader.readLine();
        }
        reader.close();
        return result;
    }

    private String shorten(String text) {
        String oneLine = text.replace("\n", " ").trim();
        return oneLine.length() > 150 ? oneLine.substring(0, 150) + "..." : oneLine;
    }

    // ---------------- JSON with String methods only ----------------

    // Finds "choices", then the first "content" key after it, then reads
    // that key's quoted string value character by character, undoing JSON
    // escapes like \n and \".
    private String extractReplyText(String json) throws AIServiceException {
        int start = json.indexOf("\"choices\"");
        if (start < 0) {
            throw new AIServiceException("Unexpected AI reply (no choices)");
        }
        int keyPos = json.indexOf("\"content\"", start);
        if (keyPos < 0) {
            throw new AIServiceException("Unexpected AI reply (no content)");
        }
        int colon = json.indexOf(':', keyPos + 9);
        if (colon < 0) {
            throw new AIServiceException("Unexpected AI reply (bad content)");
        }
        // Skip spaces after ':' - the value must start with a quote.
        int openQuote = colon + 1;
        while (openQuote < json.length() && json.charAt(openQuote) == ' ') {
            openQuote++;
        }
        if (openQuote >= json.length() || json.charAt(openQuote) != '"') {
            throw new AIServiceException("AI reply had no text (content is empty)");
        }

        String result = "";
        int i = openQuote + 1;
        while (i < json.length()) {
            char c = json.charAt(i);
            if (c == '"') {
                return result;                 // closing quote = end of the value
            }
            if (c == '\\' && i + 1 < json.length()) {
                char next = json.charAt(i + 1);
                if (next == 'n') { result += '\n'; }
                else if (next == 't') { result += ' '; }
                else if (next == 'r') { /* skip */ }
                else if (next == 'u' && i + 5 < json.length()) {
                    String hex = json.substring(i + 2, i + 6);
                    result += (char) Integer.parseInt(hex, 16);
                    i += 4;
                } else {
                    result += next;            // \" \\ \/
                }
                i += 2;
            } else {
                result += c;
                i++;
            }
        }
        throw new AIServiceException("Unexpected AI reply (text not closed)");
    }

    // Makes user text safe to put inside a JSON string.
    private String escapeJson(String text) {
        String result = "";
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') result += "\\\"";
            else if (c == '\\') result += "\\\\";
            else if (c == '\n') result += "\\n";
            else if (c == '\r') result += "\\r";
            else if (c == '\t') result += "\\t";
            else if (c < 0x20) result += " ";
            else result += c;
        }
        return result;
    }
}
