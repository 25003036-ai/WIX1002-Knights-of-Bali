// ==================== ApiClient.cs ====================
// Written by Member 4 (C# GUI). The ONLY place in the C# project that talks
// to the Java backend. One method per endpoint in API_CONTRACT.md.
//
// Rules followed here (frontend/AGENTS.md section 1 & 3):
//   * Zero business logic - we only build URLs and hand back the raw text.
//   * Every value is URL-encoded with Uri.EscapeDataString.
//   * If Java is not running, every call returns the friendly ERROR line
//     below instead of throwing, so the UI never crashes on stage.
//
// Auth (public-auth hardening, API_CONTRACT.md "Authentication"):
//   * /api/login takes userId + password and answers
//     OK|ROLE|UserID|Name|Points|Level|Badge|TOKEN (8 fields; token last).
//   * Every state-changing method takes the session token (not a bare
//     user ID); the backend only accepts userId= while bound to localhost.
//   * A rejected token answers SessionExpiredMessage; Session.cs turns
//     that into "log the user out with a session expired message" - the
//     pages never need to check for it themselves.
using System;
using System.Globalization;
using System.Net.Http;
using System.Net.Http.Headers;

namespace KnightsOfBaliUI
{
    public class ApiClient
    {
        public const string BaseUrl = "http://localhost:8080";

        // Exact message required by frontend/AGENTS.md when the server is down.
        public const string OfflineMessage =
            "ERROR|Cannot connect to Java Backend. Please start Main.java first!";

        // Exact line the backend answers when a token is missing, invalid,
        // expired or revoked (API_CONTRACT.md - one message for all four).
        public const string SessionExpiredMessage =
            "ERROR|UnauthorizedAccessException|Session expired or not logged in - please login again";

        // One shared HttpClient for the whole app. /api/askAI can legitimately
        // take ~38 s, so the client timeout is generous.
        private static readonly HttpClient Http = CreateClient();

        private static HttpClient CreateClient()
        {
            HttpClient client = new HttpClient();
            client.Timeout = TimeSpan.FromSeconds(90);
            return client;
        }

        private string Get(string pathAndQuery)
        {
            try
            {
                return Http.GetStringAsync(BaseUrl + pathAndQuery)
                           .GetAwaiter()
                           .GetResult();
            }
            catch (Exception)
            {
                return OfflineMessage;
            }
        }

        private string Post(string pathAndQuery, byte[] bytes)
        {
            try
            {
                using (ByteArrayContent content = new ByteArrayContent(bytes))
                {
                    content.Headers.ContentType =
                        new MediaTypeHeaderValue("application/octet-stream");
                    HttpResponseMessage response = Http
                        .PostAsync(BaseUrl + pathAndQuery, content)
                        .GetAwaiter()
                        .GetResult();
                    return response.Content.ReadAsStringAsync().GetAwaiter().GetResult();
                }
            }
            catch (Exception)
            {
                return OfflineMessage;
            }
        }

        private static string Enc(string value)
        {
            return Uri.EscapeDataString(value == null ? "" : value);
        }

        private static string Num(double value)
        {
            return value.ToString("0.######", CultureInfo.InvariantCulture);
        }

        // GET /api/login?userId=U001&password=...
        // -> OK|ROLE|UserID|Name|Points|Level|Badge|Token
        // A legacy account stores the offered password on this first login.
        public string Login(string userId, string password)
        {
            return Get("/api/login?userId=" + Enc(userId)
                       + "&password=" + Enc(password));
        }

        // GET /api/register?name=...&role=LOCAL&password=...  (password >= 6)
        // -> OK|U005|Registered successfully
        public string Register(string name, string role, string password)
        {
            return Get("/api/register?name=" + Enc(name)
                       + "&role=" + Enc(role)
                       + "&password=" + Enc(password));
        }

        // POST /api/logout?token=...  -> OK|Logged out
        // Also OK for an unknown token, so it is safe after a restart.
        public string Logout(string token)
        {
            return Post("/api/logout?token=" + Enc(token), new byte[0]);
        }

        // GET /api/leaderboard
        // -> Rank|Name|Role|Points|Level|Badge (one per line) or EMPTY
        public string GetLeaderboard()
        {
            return Get("/api/leaderboard");
        }

        // GET /api/spots
        // -> BIN|id|area|desc|bins|NONE[|lat|lng]
        //    DIRTY|id|area|desc|reporter|status|photo[|lat|lng]
        public string GetSpots()
        {
            return Get("/api/spots");
        }

        // GET /api/addBin?token=...&area=...&desc=...&bins=...[&lat&lng]  (Gov)
        public string AddBin(string token, string area, string desc, string bins)
        {
            return AddBin(token, area, desc, bins, GeoPoint.Unknown);
        }

        public string AddBin(string token, string area, string desc, string bins, GeoPoint point)
        {
            string url = "/api/addBin?token=" + Enc(token)
                       + "&area=" + Enc(area)
                       + "&desc=" + Enc(desc)
                       + "&bins=" + Enc(bins);
            if (point.IsValid)
            {
                url += "&lat=" + Num(point.Latitude) + "&lng=" + Num(point.Longitude);
            }
            return Get(url);
        }

        // GET /api/reportDirty?token=...&area=...&desc=...[&photo&lat&lng]
        public string ReportDirty(string token, string area, string desc)
        {
            return ReportDirty(token, area, desc, "", GeoPoint.Unknown);
        }

        public string ReportDirty(string token, string area, string desc,
                                  string photoFileName, GeoPoint point)
        {
            string url = "/api/reportDirty?token=" + Enc(token)
                       + "&area=" + Enc(area)
                       + "&desc=" + Enc(desc);
            if (!string.IsNullOrEmpty(photoFileName))
            {
                url += "&photo=" + Enc(photoFileName);
            }
            if (point.IsValid)
            {
                url += "&lat=" + Num(point.Latitude) + "&lng=" + Num(point.Longitude);
            }
            return Get(url);
        }

        // GET /api/cleanSpot?token=...&spotId=...&photo=...  (Gov only)
        public string CleanSpot(string token, string spotId, string photo)
        {
            return Get("/api/cleanSpot?token=" + Enc(token)
                       + "&spotId=" + Enc(spotId)
                       + "&photo=" + Enc(photo));
        }

        // GET /api/events
        // -> EventID|Title|Category|Date|MaxCap|Count|P1,P2[|lat|lng] or EMPTY
        public string GetEvents()
        {
            return Get("/api/events");
        }

        // GET /api/createEvent?...  (Organizer only)
        public string CreateEvent(string token, string title, string category,
                                  string date, int maxCap)
        {
            return CreateEvent(token, title, category, date, maxCap, GeoPoint.Unknown);
        }

        public string CreateEvent(string token, string title, string category,
                                  string date, int maxCap, GeoPoint point)
        {
            string url = "/api/createEvent?token=" + Enc(token)
                       + "&title=" + Enc(title)
                       + "&category=" + Enc(category)
                       + "&date=" + Enc(date)
                       + "&maxCap=" + maxCap.ToString(CultureInfo.InvariantCulture);
            if (point.IsValid)
            {
                url += "&lat=" + Num(point.Latitude) + "&lng=" + Num(point.Longitude);
            }
            return Get(url);
        }

        // GET /api/joinEvent?token=...&eventId=...
        public string JoinEvent(string token, string eventId)
        {
            return Get("/api/joinEvent?token=" + Enc(token)
                       + "&eventId=" + Enc(eventId));
        }

        // GET /api/logTrash?token=...&eventId=...&type=Plastic&weight=4.5
        public string LogTrash(string token, string eventId, string type, double weight)
        {
            return Get("/api/logTrash?token=" + Enc(token)
                       + "&eventId=" + Enc(eventId)
                       + "&type=" + Enc(type)
                       + "&weight=" + weight.ToString("0.###", CultureInfo.InvariantCulture));
        }

        // GET /api/askAI?item=...  -> OK|advice  or  FALLBACK|advice
        public string AskAI(string item)
        {
            return Get("/api/askAI?item=" + Enc(item));
        }

        // GET /api/pendingCount  -> OK|3   (Gov alert banner)
        public string PendingCount()
        {
            return Get("/api/pendingCount");
        }

        // GET /api/report?token=...  -> OK|line1|line2|line3  (Organizer only)
        public string GenerateReport(string token)
        {
            return Get("/api/report?token=" + Enc(token));
        }

        // ---------------- photos ----------------

        // POST /api/photo?token=... with the raw JPEG/PNG in the body.
        // -> OK|S002_1732000123.jpg  (the stored name to send to report/clean)
        public string UploadPhoto(string token, byte[] bytes)
        {
            if (bytes == null || bytes.Length == 0)
            {
                return "ERROR|InvalidInput|Empty photo";
            }
            return Post("/api/photo?token=" + Enc(token), bytes);
        }

        // GET /api/verifyPhoto?token=...&name=...
        // -> OK|rubbish|what the AI saw   OK|clean|why   OK|unsure|why
        //    FALLBACK|offline text (report is still allowed)
        // Java remembers the verdict and refuses reportDirty for a "clean" one.
        public string VerifyPhoto(string token, string photoName)
        {
            return Get("/api/verifyPhoto?token=" + Enc(token)
                     + "&name=" + Enc(photoName));
        }

        // GET /api/photo?name=... -> bytes, or null when missing / offline.
        public byte[] DownloadPhoto(string fileName)
        {
            if (string.IsNullOrEmpty(fileName)) { return null; }
            try
            {
                return Http.GetByteArrayAsync(
                    BaseUrl + "/api/photo?name=" + Enc(fileName)).GetAwaiter().GetResult();
            }
            catch (Exception)
            {
                return null;
            }
        }
    }
}
