// ==================== SessionStore.cs ====================
// "Remember me on this PC". session.txt stores the login TOKEN plus the
// profile fields the backend reported (userId, role, name, points, level,
// badge) - pipe-delimited on one line, the app's own file format:
//
//     TOKEN|USERID|ROLE|NAME|POINTS|LEVEL|BADGE
//
// The password is never written to disk. An old session.txt written by the
// pre-auth app holds a bare user ID ("U001"); that format is still parsed
// so the app can greet the user, but it can no longer log in - the file is
// cleared and the sign-in screen asks for the password.
using System;
using System.IO;

namespace KnightsOfBaliUI
{
    public static class SessionStore
    {
        // Settable so tests can use a temp file instead of the real profile.
        public static string FilePath { get; set; } = DefaultPath();

        // What Load() hands back: the token plus the remembered profile.
        public class Remembered
        {
            public string Token;
            public string UserId;
            public string Role;
            public string Name;
            public int Points;
            public int Level;
            public string Badge;
        }

        private static string DefaultPath()
        {
            string dir = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                "KnightsOfBali");
            return Path.Combine(dir, "session.txt");
        }

        // The remembered session, or null when nothing usable is stored.
        public static Remembered Load()
        {
            try
            {
                if (!File.Exists(FilePath)) { return null; }
                string text = File.ReadAllText(FilePath).Trim();
                if (text.Length == 0) { return null; }

                string[] fields = text.Split('|');

                // Pre-auth format: a bare "U001" - no token, cannot log in.
                if (fields.Length == 1)
                {
                    return null;
                }

                Remembered remembered = new Remembered();
                remembered.Token = fields[0].Trim();
                if (remembered.Token.Length != 32 || !IsHex(remembered.Token))
                {
                    return null;
                }
                remembered.UserId = fields.Length > 1 ? fields[1].Trim() : "";
                remembered.Role = fields.Length > 2 ? fields[2].Trim() : "";
                remembered.Name = fields.Length > 3 ? fields[3].Trim() : "";
                remembered.Points = fields.Length > 4 ? ToInt(fields[4]) : 0;
                remembered.Level = fields.Length > 5 ? ToInt(fields[5]) : 0;
                remembered.Badge = fields.Length > 6 ? fields[6].Trim() : "";
                return remembered;
            }
            catch (Exception)
            {
                return null;
            }
        }

        // Saves the token and the profile fields - never the password.
        public static void Save(string token, string userId, string role, string name,
                                int points, int level, string badge)
        {
            try
            {
                string directory = Path.GetDirectoryName(FilePath);
                if (!string.IsNullOrEmpty(directory) && !Directory.Exists(directory))
                {
                    Directory.CreateDirectory(directory);
                }
                string safeName = (name ?? "").Replace("|", " ");
                string safeBadge = (badge ?? "").Replace("|", " ");
                File.WriteAllText(FilePath, (token ?? "").Trim()
                    + "|" + (userId ?? "").Trim()
                    + "|" + (role ?? "").Trim()
                    + "|" + safeName.Trim()
                    + "|" + points.ToString(System.Globalization.CultureInfo.InvariantCulture)
                    + "|" + level.ToString(System.Globalization.CultureInfo.InvariantCulture)
                    + "|" + safeBadge.Trim());
            }
            catch (Exception)
            {
                // Never block a login because the profile folder is read-only.
            }
        }

        public static void Clear()
        {
            try
            {
                if (File.Exists(FilePath)) { File.Delete(FilePath); }
            }
            catch (Exception)
            {
            }
        }

        private static bool IsHex(string value)
        {
            foreach (char c in value)
            {
                bool hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f')
                           || (c >= 'A' && c <= 'F');
                if (!hex) { return false; }
            }
            return true;
        }

        private static int ToInt(string text)
        {
            int value;
            int.TryParse(text, System.Globalization.NumberStyles.Integer,
                System.Globalization.CultureInfo.InvariantCulture, out value);
            return value;
        }
    }
}
