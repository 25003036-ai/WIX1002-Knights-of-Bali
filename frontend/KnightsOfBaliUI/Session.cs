// ==================== Session.cs ====================
// Written by Member 4 (C# GUI). Holds WHO is logged in, exactly as the Java
// backend reported it. The GUI never calculates points, levels or badges:
// after any action that can change points, Refresh() asks /api/login again and
// the new values replace these ones.
//
// Auth hardening: the session now carries the backend's 24-hour TOKEN, and
// every state-changing call goes out with it (ApiClient). The password stays
// in memory only - it is never written to disk - so Refresh() can re-ask
// /api/login, which is also the profile endpoint. When the backend rejects
// the token (expired / revoked / server restarted), any ApiReply whose raw
// text is ApiClient.SessionExpiredMessage raises SessionExpired, and AppShell
// logs the user out with the "session expired" message.
using System;
using System.Globalization;

namespace KnightsOfBaliUI
{
    public static class Session
    {
        private static readonly ApiClient Api = new ApiClient();

        public static string UserId { get; private set; }
        public static string Role { get; private set; }
        public static string Name { get; private set; }
        public static int Points { get; private set; }
        public static int Level { get; private set; }
        public static string Badge { get; private set; }

        // The 24-hour session token from /api/login. Empty when logged out.
        public static string Token { get; private set; }

        // Memory only, never persisted: lets Refresh() call /api/login (the
        // profile endpoint) without asking the user to retype the password.
        // AppShell keeps a copy for the remembered-token relaunch path.
        public static string Password { get { return password; } }
        private static string password;

        public static bool IsLoggedIn { get { return !string.IsNullOrEmpty(Token); } }
        public static bool IsGov { get { return Role == "GOV"; } }
        public static bool IsOrganizer { get { return Role == "ORGANIZER"; } }

        // Progress bar fill for the dashboard. Display only - the real level
        // and badge always come from Java.
        public static int ProgressPercent { get { return Points % 100; } }

        // Raised when the backend rejected the token: "session expired".
        // AppShell subscribes once and returns to the Welcome screen.
        public static event EventHandler SessionExpired;

        // Loads the profile from the backend.
        // Returns null on success, or the ERROR ApiResult to show the user.
        public static ApiResult Login(string userId, string passwordIn)
        {
            ApiResult result = new ApiResult(Api.Login(userId, passwordIn));
            if (!result.IsOk)
            {
                return result;
            }
            // OK|ROLE|UserID|Name|Points|Level|Badge|Token
            Role = result.Field(1);
            UserId = result.Field(2);
            Name = result.Field(3);
            Points = ToInt(result.Field(4));
            Level = ToInt(result.Field(5));
            Badge = result.Field(6);
            Token = result.Field(7);
            password = passwordIn;
            return null;
        }

        // Re-reads this user's points/level/badge from Java after a mutation.
        public static ApiResult Refresh()
        {
            if (!IsLoggedIn)
            {
                return null;
            }
            return Login(UserId, password);
        }

        // Relaunch path: the remembered token is probed against the backend
        // with a harmless authenticated call. A live token gets an ordinary
        // error (unknown event); a dead one gets SessionExpiredMessage, which
        // this method reports to the caller exactly like a failed login.
        // On success the session fields are filled from the remembered
        // profile (AppShell passed them in) and, when a password was
        // remembered, the profile is re-read through /api/login for exact
        // points/level/badge.
        // Returns null on success, or the ERROR ApiResult to show the user.
        public static ApiResult LoginByToken(string token, string rememberedPasswordIn,
                                             string userIdIn, string roleIn,
                                             string nameIn, int pointsIn,
                                             int levelIn, string badgeIn)
        {
            ApiClient api = new ApiClient();
            ApiResult probe = new ApiResult(api.JoinEvent(token, "PROBE"));
            if (probe.Raw == ApiClient.SessionExpiredMessage)
            {
                return probe;
            }

            // Token alive: session restored from the remembered profile...
            Token = token;
            UserId = userIdIn;
            Role = roleIn;
            Name = nameIn;
            Points = pointsIn;
            Level = levelIn;
            Badge = badgeIn;
            password = rememberedPasswordIn;

            // ...and corrected by the profile endpoint when we can call it.
            if (!string.IsNullOrEmpty(userIdIn) && !string.IsNullOrEmpty(rememberedPasswordIn))
            {
                ApiResult refresh = Login(userIdIn, rememberedPasswordIn);
                if (refresh != null)
                {
                    // The password no longer matches (changed on another
                    // machine's first-login migration). The token still
                    // works for actions, so keep the session; the next
                    // mutation that fails will handle itself.
                    return null;
                }
            }
            return null;
        }

        public static void Logout()
        {
            UserId = null;
            Role = null;
            Name = null;
            Points = 0;
            Level = 0;
            Badge = null;
            Token = null;
            password = null;
        }

        // Call after every state-changing API reply. Returns true when the
        // token was rejected (the caller should stop and show nothing - the
        // SessionExpired subscribers take the user to the Welcome screen).
        public static bool NotifyIfSessionExpired(ApiResult result)
        {
            if (result != null && result.Raw == ApiClient.SessionExpiredMessage)
            {
                Logout();
                EventHandler handler = SessionExpired;
                if (handler != null) { handler(null, EventArgs.Empty); }
                return true;
            }
            return false;
        }

        private static int ToInt(string text)
        {
            int value;
            int.TryParse(text, NumberStyles.Integer, CultureInfo.InvariantCulture, out value);
            return value;
        }
    }
}
