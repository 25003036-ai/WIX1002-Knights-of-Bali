// ==================== SupabaseConfig.java ====================
// Reads the optional Supabase settings from config.txt, using the same
// tolerant key=value parsing style as AIHelper (blank lines skipped,
// values trimmed, missing file fine). The whole class never throws: no
// config.txt, half-configured keys, or an unreadable file all resolve
// to enabled() == false, and the app then runs purely file-based
// (the original WIX1002 behaviour).
public final class SupabaseConfig {
    private final String url;
    private final String anonKey;

    // Package-visible so OfflineSyncTest can build a stub config without
    // touching config.txt or the network.
    SupabaseConfig(String url, String anonKey) {
        this.url = url;
        this.anonKey = anonKey;
    }

    // Parses config.txt once. Absent/blank/paste-placeholder values mean
    // "not configured" (enabled() false), never an error.
    public static SupabaseConfig load() {
        String url = readValue("SUPABASE_URL");
        String key = readValue("SUPABASE_ANON_KEY");
        return new SupabaseConfig(url == null ? "" : url, key == null ? "" : key);
    }

    // True only when both keys are present and the URL looks like a real
    // project URL; anything else keeps the sync layer switched off.
    public boolean enabled() {
        return url.startsWith("https://")
                && url.indexOf('.', 8) > 8          // host has a domain part
                && !url.contains("PASTE")
                && !anonKey.isEmpty()
                && !anonKey.contains("PASTE");
    }

    public String url() { return url; }
    public String anonKey() { return anonKey; }

    // key=value lookup over config.txt: null when the file or the key is
    // missing. '#' comment lines and blanks are skipped like AIHelper.
    private static String readValue(String key) {
        java.io.File file = new java.io.File("config.txt");
        if (!file.exists()) {
            return null;
        }
        java.io.BufferedReader reader = null;
        try {
            reader = new java.io.BufferedReader(new java.io.FileReader(file));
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
            return null;                       // unreadable config = disabled
        } finally {
            if (reader != null) {
                try { reader.close(); } catch (Exception ignored) { }
            }
        }
    }
}
