# API_CONTRACT.md — Java Backend <-> C# Frontend Bridge

Base URL: `http://localhost:8080`
Encoding: URL-encode all query parameter values (`Uri.EscapeDataString` in C#; `URLDecoder.decode(..., UTF_8)` in Java).

## Authentication (public-auth hardening)

Login is by **user ID + password**; every state-changing call is
authenticated by a **session token**. Read-only endpoints (leaderboard,
spots, events, pendingCount, photo GET, askAI) stay public.

- `password=` on `/api/login` and `/api/register`; minimum **6 characters**
  for registration. Passwords are stored as salted SHA-256 hashes in
  `users.txt` — never in plain text, never logged.
- A successful login replies `OK|role|userId|name|points|level|badge|token`
  (one extra trailing field). The token is 32 hex chars, valid for **24
  hours**, memory-only (a backend restart logs everyone out).
- Every state-changing endpoint takes `token=` in place of `userId=`.
- **localhost bypass:** a bare `userId=` (no token) is still accepted **only
  when the server is bound to localhost** (`SERVER_HOST` absent or
  `localhost` in `config.txt`), so ConsoleMenu, SmokeTest and local demos
  keep working. When bound to `0.0.0.0` (LAN/public), the bypass is off and
  every state-changing call **must** carry a valid `token=`.
- Token failures reply `ERROR|UnauthorizedAccessException|...` (invalid,
  expired or missing token — deliberately the same message, so tokens
  cannot be probed).
- Legacy accounts (from an old 5-field `users.txt`) have no stored password
  yet: the **first successful login** stores the offered password (at least
  6 characters) — self-service migration, no admin action.
- `POST /api/logout?token=...` revokes one session; `OK|Logged out` even
  for an unknown token.

## Web frontend (no contract changes)

`ApiServer` also serves a browser frontend from `frontend/web/` at
`http://localhost:8080/` via `StaticServer.java` (root context; `/api/` wins
for endpoints). No endpoint, parameter or response shape changed — the web
client speaks the exact same pipe protocol as the C# client. Run
`java -cp backend/out Main` from the repo root and open
`http://localhost:8080/`. Path traversal is blocked (`..` is canonicalised
inside `frontend/web/`), unknown files return a 404 text page.

## Response Format Conventions
- **Success (single line):** `OK|<field1>|<field2>|...`
- **Success (multi-line list):** One pipe-delimited record per line (`\n`-separated), or `EMPTY` if zero records.
- **Custom Exception / Rule Error:** `ERROR|<ExceptionName>|<Human-readable message>`
- **AI Offline Fallback:** `FALLBACK|<Offline Bali waste-sorting advice>`

## Coordinate Fields (spots & events)
- `Lat`/`Lng` are trailing fields in decimal degrees with **6 decimals** (e.g. `-8.718000`, `115.168600`), always serialized with a `.` decimal point.
- `0.000000|0.000000` means **unknown location**: the GUI must fall back to the area/name label and must NOT pin these on the map.
- The C# client should read seats for events from fields 4/5 (`MaxCap`/`Count`) — the coordinates are appended **after** the participants field.
- Old records saved before this change have no trailing coordinates and load as unknown location (the backend reader tolerates both widths).

**Authority over points, levels and badges:** every `Points`, `Level` and `Badge`
field below is computed by Java (`User`, `BaliEcoManager.logTrash()`,
`User.calculateBonusPoints()`) and only echoed as text. The C# GUI computes
none of these values; it re-renders whatever Java returns.

## Endpoints

| Endpoint & Query Params | Java Method | Success Response | Error / Fallback Example |
| :--- | :--- | :--- | :--- |
| `GET /api/login?userId=U001&password=...` | `manager.authenticate()` + `manager.createSession()` | `OK\|ROLE\|UserID\|Name\|Points\|Level\|Badge\|Token` | `ERROR\|NotFound\|User not found` / `ERROR\|InvalidInput\|Invalid user ID or password` |
| `GET /api/register?name=...&role=LOCAL&password=...` | `manager.registerUser()` (password >= 6 chars) | `OK\|U005\|Registered successfully` | `ERROR\|InvalidInput\|Invalid role` / `ERROR\|InvalidInput\|Password must be at least 6 characters` |
| `POST /api/logout?token=...` | `manager.invalidateSession()` | `OK\|Logged out` | (none — unknown tokens also reply `OK`) |
| `GET /api/leaderboard` | `manager.getLeaderboard()` | Lines: `Rank\|Name\|Role\|Points\|Level\|Badge` | `EMPTY` |
| `GET /api/spots` | `manager.getAllSpotsText()` | Lines: `BIN\|SpotID\|Area\|Desc\|Bins\|NONE\|lat\|lng` (8) or `DIRTY\|SpotID\|Area\|Desc\|ReporterID\|Status\|Photo\|lat\|lng` (9) | `EMPTY` |
| `GET /api/addBin?token=...&area=...&desc=...&bins=...[&lat&lng]` (`userId=` accepted only on localhost) | `manager.addBinSpot()` | `OK\|S005\|Bin spot added` | `ERROR\|UnauthorizedAccessException\|Session expired or not logged in - please login again` / `ERROR\|UnauthorizedAccessException\|Only Gov Employees can add bin spots` |
| `GET /api/reportDirty?token=...&area=...&desc=...[&photo&lat&lng]` (`userId=` localhost only) | `manager.reportDirtySpot()` | `OK\|S009\|Dirty spot reported` | `ERROR\|UnauthorizedAccessException\|Session expired or not logged in - please login again` / `ERROR\|InvalidInput\|Area and description required` / `ERROR\|UnverifiedEvidenceException\|The AI saw no rubbish in this photo: ...` (only when that photo already has a `clean` verdict) |
| `GET /api/verifyPhoto?token=...&name=...` (`userId=` localhost only) | `aiHelper.checkPhoto()` then `manager.recordPhotoVerdict()` | `OK\|rubbish\|plastic bottles on the sand` / `OK\|clean\|empty footpath` / `OK\|unsure\|too dark` | `FALLBACK\|<offline advice>` (AI unavailable: the report is still accepted) |
| `GET /api/cleanSpot?token=...&spotId=...&photo=...` (`userId=` localhost only) | `manager.verifyDirtySpot()` | `OK\|Spot marked CLEANED` | `ERROR\|MissingEvidenceException\|Valid .jpg/.png photo path required` / `ERROR\|UnauthorizedAccessException\|...` |
| `POST /api/photo?token=...` (body = raw jpg/png, max 5 MB; `userId=` localhost only) | `manager.storeSpotPhoto()` | `OK\|S002_1732000123.jpg` (stored file name) | `ERROR\|InvalidInput\|Unsupported photo format (jpg or png only)` / `ERROR\|InvalidInput\|Photo too large` / `ERROR\|UnauthorizedAccessException\|Session expired or not logged in - please login again` |
| `GET /api/photo?name=S002_1732000123.jpg` | `manager.readSpotPhoto()` | raw image bytes with `Content-Type: image/jpeg` or `image/png` | `ERROR\|NotFound\|No such photo` |
| `GET /api/events` | `manager.getEventsText()` | Lines: `EventID\|Title\|Category\|Date\|MaxCap\|Count\|P1,P2\|lat\|lng` (9) | `EMPTY` |
| `GET /api/createEvent?token=...&title=...&category=...&date=...&maxCap=20[&lat&lng]` (`userId=` localhost only) | `manager.createEvent()` | `OK\|E004\|Event created` | `ERROR\|UnauthorizedAccessException\|Only Organizers can create events` |
| `GET /api/joinEvent?token=...&eventId=...` (`userId=` localhost only) | `manager.joinEvent()` | `OK\|Joined event!` | `ERROR\|EventFullException\|Event is already full!` / `ERROR\|DuplicateJoinException\|Already joined this event` |
| `GET /api/logTrash?token=...&eventId=...&type=Plastic&weight=4.5` (`userId=` localhost only) | `manager.logTrash()` | `OK\|45\|Level 1\|Bali Scout` (4.5 kg = 45 pts) | `ERROR\|InvalidTrashInputException\|Weight must be > 0 and <= 500 kg` |
| `GET /api/askAI?item=oily+banana+leaf` | `aiHelper.ask()` | `OK\|Put banana leaf in Green Organic bin...` | `FALLBACK\|AI Sorter is currently offline. General Bali Rule: ...` |
| `GET /api/pendingCount` | `ApiServer.pendingCount()` | `OK\|3` (count of PENDING dirty spots) | `OK\|0` |
| `GET /api/report?token=...` (`userId=` localhost only, Organizer only) | `manager.generateSummaryReport()` | `OK\|Total trash collected: 4.5 kg\|Cleaned spots: 1\|Top volunteer: Kadek (60 pts)` | `ERROR\|UnauthorizedAccessException\|Only Event Organizers can generate impact reports` |

## Map coordinates and photos

- `lat` and `lng` are decimal degrees with 6 decimals (`-8.718000`, `115.168600`).
  They are written **last** on every line so a file or reply from before the
  map redesign still parses.
- `0|0` (or two empty fields) means **location unknown**; the client then places
  the pin by area name and labels it approximate.
- Missing, non-numeric or out-of-range coordinates become `0|0`; a bad GPS
  reading never fails a whole report.
- `photo` is a **file name inside `data/photos/`**, never an absolute Windows
  path. Older rows that still hold a path keep working: `verifyDirtySpot`
  copies the file into the store and saves the portable name.
- Photo upload checks the magic bytes (JPEG `FF D8 FF`, PNG `89 50 4E 47`),
  ignores the client's claimed type, and refuses names containing `/`, `\`,
  `:` or `..` when serving.

## C# Client Mapping (`frontend/KnightsOfBaliUI/ApiClient.cs`)

One method per endpoint, all returning the raw reply text. If Java is not
running, every method returns `ERROR|Cannot connect to Java Backend. Please
start Main.java first!` instead of throwing.

Auth changes for the C# client (Member 4 scope): `Login(userId, password)`
parses the 8-field reply and keeps the last field (token) instead of relying
on a bare `userId=`; every state-changing method appends `token=`. Token-auth
errors (`Session expired or not logged in`) should log the user out with a
"session expired" message.

| ApiClient method | Endpoint it calls |
| :--- | :--- |
| `Login(string userId)` | `GET /api/login?userId=` |
| `Register(string name, string role)` | `GET /api/register?name=&role=` |
| `GetLeaderboard()` | `GET /api/leaderboard` |
| `GetSpots()` | `GET /api/spots` |
| `AddBin(string userId, string area, string desc, string bins)` | `GET /api/addBin` |
| `ReportDirty(string userId, string area, string desc)` | `GET /api/reportDirty` |
| `CleanSpot(string userId, string spotId, string photo)` | `GET /api/cleanSpot` |
| `GetEvents()` | `GET /api/events` |
| `CreateEvent(string userId, string title, string category, string date, int maxCap)` | `GET /api/createEvent` |
| `JoinEvent(string userId, string eventId)` | `GET /api/joinEvent` |
| `LogTrash(string userId, string eventId, string type, double weight)` | `GET /api/logTrash` |
| `AskAI(string item)` | `GET /api/askAI` |
| `PendingCount()` | `GET /api/pendingCount` |
| `GenerateReport(string userId)` | `GET /api/report` |
| `AddBin(..., GeoPoint point)` | `GET /api/addBin` with `lat`/`lng` |
| `ReportDirty(..., string photo, GeoPoint point)` | `GET /api/reportDirty` with `photo`/`lat`/`lng` |
| `CreateEvent(..., GeoPoint point)` | `GET /api/createEvent` with `lat`/`lng` |
| `UploadPhoto(string userId, byte[] bytes)` | `POST /api/photo` |
| `VerifyPhoto(string userId, string name)` | `GET /api/verifyPhoto` |
| `DownloadPhoto(string name)` | `GET /api/photo` |
