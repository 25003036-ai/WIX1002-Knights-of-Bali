# Frontend Agent Instructions (C# Desktop GUI — Knights of Bali)

Applies to all files under `frontend/`.

## 1. Core Architecture Rules (Thin Client)
- **Framework:** C# Windows Forms or WPF desktop application.
- **Zero Business Logic in C#:** NEVER compute points, levels, badges, event capacity checks, or read/write `data/*.txt` directly in C#. Every action must call Java's `http://localhost:8080` server through a single shared `ApiClient.cs` (`System.Net.Http.HttpClient`).
- **Role-Based UI + Backend Enforcement:** Show role-specific controls (`Add Bin Spot` & `Upload Proof & Mark Cleaned` for `GOV`; `Create Campaign / Event` for `ORGANIZER`), AND always handle Java `ERROR|...` replies gracefully via `MessageBox.Show(...)` so custom exceptions can be demonstrated live.
- **Offline / Server-Down Resilience:** If Java is not running, `ApiClient.cs` must catch the exception and return `ERROR|Cannot connect to Java Backend. Please start Main.java first!` without crashing the UI.

## 2. Required Screens (phone-style app; Map to `API_CONTRACT.md`)
1. **Welcome -> Sign in / Create account:** User ID login (`/api/login`), Name + Role registration (`/api/register`). A saved ID in `%LOCALAPPDATA%\KnightsOfBali\session.txt` auto-logs in on the next launch; logging out clears it.
2. **Map (primary screen):** `WebView2` showing the bundled `web/map.html` (Leaflet + OpenStreetMap). Pins from `/api/spots` every 5 s, event pins from `/api/events`, GOV pending banner from `/api/pendingCount`. Camera reporting uploads through `POST /api/photo` then `/api/reportDirty`; GOV marks cleaned with `/api/cleanSpot`; cleaned pins move to "Recently cleaned".
3. **Events:** Events grid with seats (`12/20`), Join (`/api/joinEvent`), Show on map, Organizer-only Create Event with a location (`/api/createEvent`), Trash Type + Weight logger (`/api/logTrash`).
4. **Eco profile:** Profile card (Name, Role, Points, Level, `ProgressBar` for `points % 100`, Badge), leaderboard (`/api/leaderboard`), Organizer impact report (`/api/report`).
5. **AI Waste Sorting Assistant:** Waste item input, Ask AI button (`/api/askAI`), multiline `RichTextBox` showing sorting instructions or `FALLBACK|...` guidance.
6. **Me / Profile:** identity from Java, auto-login state, Switch account and Log out.

Pages live in `Pages`-style UserControls (`WelcomePage.cs`, `SignInPage.cs`, `RegisterPage.cs`, `MapPage.cs`, `EventsPage.cs`, `EcoPage.cs`, `AiPage.cs`, `ProfilePage.cs`) hosted by `AppShell.cs`, with `NavBar.cs` at the bottom. Allowed packages: `Microsoft.Web.WebView2`, `AForge.Video.DirectShow` (plus `AForge.Video`). Do not add more without asking.

## 3. Query Encoding & Parsing
- Always URL-encode user input with `Uri.EscapeDataString(...)` (especially Windows photo file paths and item descriptions).
- Parse responses by checking `StartsWith("OK|")`, `StartsWith("FALLBACK|")`, or `StartsWith("ERROR|")`, then splitting on `|`.

## 4. Verification Commands (Windows PowerShell)
1. **Build C# project:**
   `dotnet build frontend/KnightsOfBaliUI/`   (the project file lives in the `KnightsOfBaliUI` subfolder)
2. **Integration checklist before PR:**
   - Start Java backend (`Main.java`), launch C# GUI, verify all 5 screens render live data.
   - Stop Java backend, click a button, verify friendly `MessageBox` appears (no crash).
   - Trigger invalid actions (e.g., negative weight, blank photo) and confirm Java's `ERROR|...` message displays cleanly.