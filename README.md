# WIX1002-Knights-of-Bali

Greetings, my liege! We are the **Knights of Bali** — four warriors from WIX1002, Universiti Malaya, building for the FOP Hackathon, Track 4: Environment & Sustainability (UN SDG 11 & 12).

One app, two faces, one shared island:

- **Java backend** — all models, business rules and file persistence (plain arrays + `data/*.txt`, WIX1002 style), plus an HTTP API and a cloud sync layer
- **Frontends** — a responsive web app (served by the backend itself) and a C# WinForms phone-style client; both are thin clients with zero business logic

## How to run

**Easiest (Windows):** double-click `Run Knights of Bali.bat`.

Or run every command from the project root, in this order.

**1. Compile the Java backend**

```
javac -d backend/out backend/src/*.java backend/src/exceptions/*.java
```

**2. Start the backend** (keep this window open — it serves `http://localhost:8080` and the console menu)

```
java -cp backend/out Main
```

The web app is then at **http://localhost:8080/** — open it in any browser (phones on the same Wi-Fi too, see `SERVER_HOST` below).

**3. Build and launch the C# desktop GUI (optional)**

```
dotnet run --project frontend/KnightsOfBaliUI
```

If .NET 8 was installed for your user only (into `%USERPROFILE%\.dotnet` rather than `C:\Program Files\dotnet`), always start the GUI with `dotnet run` as shown. Running `KnightsOfBaliUI.exe` directly then reports "You must install .NET to run this application", because the app host only searches the shared install folder; setting `DOTNET_ROOT=%USERPROFILE%\.dotnet` also works.

## Cloud sync (Supabase) — works out of the box

Every device running this repo shares one cloud database: a spot that the government marks CLEANED disappears from every user's map, live (Supabase Realtime). The app is offline-first: it always works on the local `data/*.txt` files, and a sync journal replays to the cloud when the network returns.

- The team's public Supabase project URL + publishable key are committed in `config.example.txt` (public by design), so a fresh clone syncs with **zero setup**.
- To use your own project instead: copy `config.example.txt` to `config.txt`, add your keys, run `docs/supabase/schema.sql` in its SQL editor. Details: `docs/supabase/setup.md`.
- To turn sync off: create a `config.txt` without `SUPABASE_` lines — the app then runs purely file-based, exactly the original design.

## Optional configuration (`config.txt`, gitignored)

| Key | Effect |
| :-- | :-- |
| `API_KEY=sk-...` | ILMU AI key for the Waste Sorter and photo verification. Without it the AI shows offline Bali sorting advice. Get one at https://console.ilmu.ai |
| `SERVER_HOST=0.0.0.0` | Let phones on the same Wi-Fi open the web app at `http://<this-pc-ip>:8080/` |

## Repository layout

```
backend/            Java sources (one class per file, WIX1002 style)
frontend/web/       responsive web client (served by the backend at /)
frontend/KnightsOfBaliUI/   C# WinForms client
docs/supabase/      schema.sql + setup guide for the cloud sync
docs/plans/         implementation plans + evidence screenshots
API_CONTRACT.md     every endpoint and response format
AGENTS.md           team conventions and member file ownership
```

Notes:
- `data/*.txt` is created automatically on first save and is gitignored, so the repository always starts from a clean state.
- The AI settings and Supabase defaults live in `config.example.txt` — copy it to `config.txt` to override anything.
