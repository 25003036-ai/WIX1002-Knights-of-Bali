# Frontend Agent Instructions (C# Desktop GUI — Knights of Bali)

Applies to all files under `frontend/`.

## 1. Core Architecture Rules (Thin Client)
- **Framework:** C# Windows Forms or WPF desktop application.
- **Zero Business Logic in C#:** NEVER compute points, levels, badges, event capacity checks, or read/write `data/*.txt` directly in C#. Every action must call Java's `http://localhost:8080` server through a single shared `ApiClient.cs` (`System.Net.Http.HttpClient`).
- **Role-Based UI + Backend Enforcement:** Show role-specific controls (`Add Bin Spot` & `Upload Proof & Mark Cleaned` for `GOV`; `Create Campaign / Event` for `ORGANIZER`), AND always handle Java `ERROR|...` replies gracefully via `MessageBox.Show(...)` so custom exceptions can be demonstrated live.
- **Offline / Server-Down Resilience:** If Java is not running, `ApiClient.cs` must catch the exception and return `ERROR|Cannot connect to Java Backend. Please start Main.java first!` without crashing the UI.

## 2. Required 5 Screens (Map to `API_CONTRACT.md`)
1. **Login & Register:** User ID login (`/api/login`), Name + Role ComboBox registration (`/api/register`).
2. **Eco-Hero Dashboard & Leaderboard:** Profile card (Name, Role, Points, Level, `ProgressBar` for `points % 100`, Badge), ranked `DataGridView`/`ListView` (`/api/leaderboard`).
3. **Bali Bin & Dirty Spot Tracker:** Bin Spots list, Dirty Spots list with `PENDING` (red) / `CLEANED` (green) indicators, Gov notification banner showing pending count, Report Dirty Spot form (`/api/reportDirty`), Gov-only Add Bin Spot (`/api/addBin`) and `OpenFileDialog` (`.jpg;.jpeg;.png`) + `PictureBox` proof preview (`/api/cleanSpot`).
4. **Community Events & Trash Logging Hub:** Events list with seats (`12/20`), Join Event (`/api/joinEvent`), Trash Type + Weight (kg) logger (`/api/logTrash`), Organizer-only Create Event form (`/api/createEvent`).
5. **AI Waste Sorting Assistant:** Waste item input, Ask AI button (`/api/askAI`), multiline `RichTextBox` showing Bali sorting instructions or `FALLBACK|...` offline guidance.

## 3. Query Encoding & Parsing
- Always URL-encode user input with `Uri.EscapeDataString(...)` (especially Windows photo file paths and item descriptions).
- Parse responses by checking `StartsWith("OK|")`, `StartsWith("FALLBACK|")`, or `StartsWith("ERROR|")`, then splitting on `|`.

## 4. Verification Commands (Windows PowerShell)
1. **Build C# project:**
   `dotnet build frontend/`
2. **Integration checklist before PR:**
   - Start Java backend (`Main.java`), launch C# GUI, verify all 5 screens render live data.
   - Stop Java backend, click a button, verify friendly `MessageBox` appears (no crash).
   - Trigger invalid actions (e.g., negative weight, blank photo) and confirm Java's `ERROR|...` message displays cleanly.