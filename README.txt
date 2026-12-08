========================================================================
 KNIGHTS OF BALI - C# DESKTOP APP GUIDE (Member 4)
 WIX1002 FOP Hackathon - Track 4: Environment & Sustainability
========================================================================

(For the main project README, build steps for the Java backend, the web
app, and the Supabase cloud sync setup, see README.md in this folder.
This file documents the C# Windows Forms client specifically.)

WHAT THIS IS
------------
The C# Windows Forms front end (frontend/KnightsOfBaliUI/) works like a
phone app: a welcome screen, sign in or create an account, and - on later
launches - straight back into the map because this PC remembers the user.

It is still a THIN CLIENT. No business logic and no local database live here:
every number, list and rule comes from the Java backend over
http://localhost:8080 through a single class, ApiClient.cs. Points, levels,
badges, seats and permissions are computed only in Java.

-----------------------------------------------------------------------
WHAT IS NEW
-----------------------------------------------------------------------
1. Welcome -> Sign in / Create account: login now needs the User ID AND a
   password (min 6 characters). Passwords are stored only as salted SHA-256
   hashes in data/users.txt - never plain text. Every state-changing call is
   authenticated by a 24-hour session token; a rejected token logs the user
   out with a "session expired" message. On the same PC, the bare
   userId= shortcut still works because the demo server binds to localhost;
   with SERVER_HOST=0.0.0.0 (other devices) tokens are mandatory.
2. Auto-login: session.txt (in %LOCALAPPDATA%\KnightsOfBali) now stores the
   login TOKEN plus the profile fields - never the password. Next launch
   shows a 1-second splash, verifies the token, and opens the Map. Logging
   out revokes the session server-side (/api/logout) and deletes the file.
   A dead token (server restarted, 24 h passed) lands on Welcome with
   "Your session expired - please sign in again."
3. Map page (replaces the old Spots grid): OpenStreetMap tiles drawn by
   Leaflet inside WebView2. Dirty spots and bins are pins for every user,
   refreshed every 5 seconds from /api/spots.
4. Camera button: takes a photo with the webcam (AForge DirectShow), stores it
   through POST /api/photo, and files the spot with its coordinate.
   GPS comes from Windows location; if that is unavailable you tap the map
   instead, and the area name is pre-filled from the nearest known area.

   AI CHECK: before the spot is filed, the stored photo is sent to ILMU's
   multimodal model (ilmu-mini-v3.3) as an image content part. The model
   answers one line - RUBBISH|what it sees, CLEAN|what is there instead, or
   UNSURE|why - and Java remembers that verdict against the photo name.
   - CLEAN: the report is refused with UnverifiedEvidenceException and the
     sheet explains why, so a photo of an empty path cannot put a pin on the
     map. The refusal happens in Java (/api/reportDirty), not only in the GUI.
   - RUBBISH: the report is filed and the sheet shows the model's summary.
   - UNSURE (dark or blurry photo): the report is filed for a human check.
   - FALLBACK (no key, no internet, API error): the check is skipped and the
     report is filed - an offline volunteer is never blocked.
   The check needs API_KEY in config.txt (copy config.example.txt); set
   VISION_MODEL only if you want a different multimodal model.
5. Marking cleaned is GOV only and needs a fresh photo; the pin leaves the map
   and appears under "Recently cleaned".
6. Events page: seats, Join, Show on map, organizer creation with a map area,
   and the trash logger.
7. Eco profile with leaderboard and the organizer impact report; AI sorter;
   Profile page with Switch account / Log out.

-----------------------------------------------------------------------
HOW TO BUILD AND RUN
-----------------------------------------------------------------------
1. Compile the Java backend (from the project root):

       javac -d backend/out $(find backend/src -name '*.java')

2. Start the backend and LEAVE THAT WINDOW OPEN:

       java -cp backend/out Main

   It prints: [ApiServer] Running at http://localhost:8080/api/

3. Build and start the GUI (second window, same project root):

       dotnet run --project frontend/KnightsOfBaliUI

   Or open frontend/KnightsOfBaliUI/KnightsOfBaliUI.csproj in Visual Studio
   and press F5.

   Requires the .NET 8 SDK on Windows 10 20H1 or newer. NuGet packages:
     Microsoft.Web.WebView2      (map view, Edge WebView2 runtime)
     AForge.Video.DirectShow     (webcam preview)
   The Leaflet library is vendored in frontend/KnightsOfBaliUI/web/leaflet,
   so no CDN is needed for the map code itself. Map TILES need internet; with
   no connection the pins still render and the page says so.

   NOTE: if .NET 8 is installed for your user only (in %USERPROFILE%\.dotnet
   instead of C:\Program Files\dotnet), always start the GUI with
   `dotnet run --project frontend/KnightsOfBaliUI`. Double-clicking
   KnightsOfBaliUI.exe then fails with "You must install .NET to run this
   application"; setting DOTNET_ROOT=%USERPROFILE%\.dotnet fixes that.

   The pages are laid out in fixed 96-dpi pixels and the app declares itself
   DPI-unaware, so Windows scales the whole window on a 125%/150% display
   instead of growing text inside boxes that stay the same size.

   The first map open may download the WebView2 runtime dependency metadata;
   if the runtime itself is missing the app shows "Map view needs the
   Microsoft Edge WebView2 runtime" and everything except the map still works.

If the Java backend is not running, the app shows:
    ERROR|Cannot connect to Java Backend. Please start Main.java first!
...and never crashes.

-----------------------------------------------------------------------
THE PAGES AND THE ENDPOINTS THEY CALL
-----------------------------------------------------------------------
Welcome / Sign in / Create account
   Login (ID + password)       -> GET /api/login?userId=...&password=...
   Register name + role + pw   -> GET /api/register?name=...&role=...&password=...
   Log out (revoke session)    -> POST /api/logout?token=...

Map (MapPage.cs, MapHost.cs, web/map.html)
   Pins for everyone, 5 s poll -> GET /api/spots
   Event pins                  -> GET /api/events
   Pending banner for GOV      -> GET /api/pendingCount
   Report dirty spot (+photo)  -> POST /api/photo, then GET /api/reportDirty
   View proof photo            -> GET /api/photo?name=...
   Mark cleaned (GOV + photo)  -> GET /api/cleanSpot
   Bin pins                    -> GET /api/spots (BIN rows)

Events (EventsPage.cs)
   List + seats                -> GET /api/events
   Join                        -> GET /api/joinEvent
   Create (organizer)          -> GET /api/createEvent (+ lat/lng)
   Log trash                   -> GET /api/logTrash

Eco (EcoPage.cs)
   Profile after any change    -> GET /api/login (ID + password, in memory)
   Leaderboard                 -> GET /api/leaderboard
   Impact report (organizer)   -> GET /api/report

AI (AiPage.cs)
   Waste item question         -> GET /api/askAI (FALLBACK| when offline)

Me (ProfilePage.cs)
   Switch account / Log out    -> revokes the session (POST /api/logout),
                                 clears the remembered token, back to Welcome

-----------------------------------------------------------------------
FILES AND DATA FORMATS THAT CHANGED (Members 1-3)
-----------------------------------------------------------------------
- spots.txt: BIN lines now 8 fields, DIRTY lines 9 fields, with |lat|lng last.
  Old 6/7-field files still load; coordinates become 0|0 = unknown.
- events.txt: 9 fields, |lat|lng appended after the participant list, so
  MaxCap stays index 4 and Count index 5.
- Photos live in data/photos/ under generated names and are served by
  /api/photo; a Windows path in an old row is copied into the store on use.
- data/ is gitignored, including data/photos/.

-----------------------------------------------------------------------
ROLE-BASED CONTROLS (enforced by Java, mirrored in the UI)
-----------------------------------------------------------------------
LOCAL / TOURIST : report dirty spots (with photo), join events, log trash
ORGANIZER       : create events (+50 pts), impact report, event location
GOV             : add bin spots, verify cleanups with photo proof (+30 pts)

Every Java rule error is shown with its exception name intact:
    UnauthorizedAccessException, MissingEvidenceException,
    EventFullException, DuplicateJoinException, InvalidTrashInputException

-----------------------------------------------------------------------
DEMO ACCOUNTS AND PASSWORDS (demo only - change them for any real use)
-----------------------------------------------------------------------
The seeded accounts in data/users.txt start WITHOUT a password: the FIRST
sign-in stores the password you type (6+ characters). For the demo, set:

    U001  LOCAL      password: bali001
    U002  ORGANIZER  password: bali002
    U003  GOV        password: bali003

(Type each one once on the sign-in screen and it sticks - stored as a salted
SHA-256 hash, so the plain word appears nowhere on disk. Or sign in with any
6+ character password of your choosing; these are just suggestions so the
team types the same thing at the demo.)

DEMO NOTE (no data folder): fresh data has no users at all - register from
the Welcome screen; the register form asks for the password there.

-----------------------------------------------------------------------
WIX1002 COMPLIANCE CHECKLIST (all items pass in this codebase)
-----------------------------------------------------------------------
Requirement                          -> Where it is satisfied
- Pure Java, no external libraries   -> backend/src has zero JARs; hashing
  uses the JDK's java.security.MessageDigest / SecureRandom
  (PasswordUtil.java). The C# side uses only NuGet packages allowed by
  frontend/AGENTS.md (WebView2, AForge) - none added by this work.
- Plain arrays + int counters, no    -> BaliEcoManager's user/spot/event/
  java.util collections                trash arrays, CleanupEvent's
  participant String[], the session store (String[] tokens + userIds +
  long[] expiry + int sessionCount); grow-by-copy in FileManager/manager;
  ApiServer bans Collections (see backend/AGENTS.md ban-check grep)
- .txt persistence, reloaded on      -> data/users.txt, spots.txt,
  restart                              events.txt, trashlog.txt,
  ai_log.txt via FileManager; passwords appended as fields 6-7
  (salt|hash) of users.txt, old 5-field lines still load
- Scanner text menu                  -> ConsoleMenu.java (login/register
  now prompt for a password there too)
- Custom exceptions with graceful    -> exceptions/ package:
  handling                              UnauthorizedAccessException (roles,
  sessions), InvalidTrashInputException, MissingEvidenceException,
  EventFullException, DuplicateJoinException, AIServiceException ->
  "ERROR|Name|message" replies shown verbatim by both frontends
- Abstract User + polymorphic        -> User.java (abstract) +
  subclasses                            LocalVolunteer, TouristVolunteer,
  Organizer, GovEmployee; role rules via overrides
- AIHelper.ask(String) with          -> AIHelper.java + AI_SORTER_API /
  AIServiceException fallback and      askAI endpoint: FALLBACK|advice
  ai_log.txt                           reply when offline; every call
  appended to data/ai_log.txt

-----------------------------------------------------------------------
VERIFY BEFORE DEMO
-----------------------------------------------------------------------
1. Java:   javac -d backend/out $(find backend/src -name '*.java')
           java -cp backend/out SmokeTest        -> all checks pass
2. C#:     dotnet test frontend/KnightsOfBaliUI.Tests
           dotnet build frontend/KnightsOfBaliUI/KnightsOfBaliUI.csproj
                                                    -> 0 warnings, 0 errors
3. Manual: start Java, start the GUI, register a LOCAL (choose a 6+ char
   password), report a spot with the camera, restart the app (it should
   auto-login to the Map via the saved token), log in as a GOV in another
   window and mark the spot cleaned with a photo, then check it left the map
   and appeared under "Recently cleaned". Restart the Java backend while the
   GUI is logged in, then try any action: the "session expired" logout is the
   intended behavior (sessions are memory-only).

-----------------------------------------------------------------------
DEMO TIPS
-----------------------------------------------------------------------
- Start with an empty data/ folder for a clean demo.
- Log in as GOV and press "Upload proof & mark cleaned" with no photo ->
  MissingEvidenceException.
- Log 0 kg of trash -> InvalidTrashInputException.
- Join the same event twice -> DuplicateJoinException (checked before
  EventFullException, which is the honest error).
- Turn Windows location off to show the tap-the-map fallback.
- The AI page shows FALLBACK| advice when config.txt has no API key - that is
  the intended offline safety path, not a bug.
