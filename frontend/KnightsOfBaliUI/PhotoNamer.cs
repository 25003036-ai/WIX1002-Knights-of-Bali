// ==================== PhotoNamer.cs ====================
// Builds the temporary file name for a camera capture. Only letters,
// digits, '-' and '_' survive, so a spot id can never inject a path.
using System;

namespace KnightsOfBaliUI
{
    public static class PhotoNamer
    {
        public static string Sanitise(string text)
        {
            if (text == null) { return ""; }
            string result = "";
            string trimmed = text.Trim();
            for (int i = 0; i < trimmed.Length && result.Length < 32; i++)
            {
                char c = trimmed[i];
                bool safe = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')
                         || (c >= '0' && c <= '9') || c == '-' || c == '_';
                result += safe ? c : '_';
            }
            return result;
        }

        public static string TempFileFor(string spotId)
        {
            string safe = Sanitise(spotId);
            if (safe.Length == 0) { safe = "photo"; }
            string dir = System.IO.Path.Combine(
                System.IO.Path.GetTempPath(), "kob");
            System.IO.Directory.CreateDirectory(dir);
            return System.IO.Path.Combine(dir,
                safe + "_" + DateTime.Now.ToString("yyyyMMdd_HHmmss") + ".jpg");
        }
    }
}
