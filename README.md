# WIX1002-Knights-of-Bali

Greetings, my liege! We are the **Knights of Bali** — four warriors from WIX1002, Universiti Malaya, building for the FOP Hackathon, Track 4: Environment & Sustainability (UN SDG 11 & 12).

One app, two faces, one shared island:

- **Java backend** — all models, business rules and file persistence (plain arrays + `data/*.txt`, WIX1002 style), plus an HTTP API and a cloud sync layer
- **Frontends** — a responsive web app (served by the backend itself) and a C# WinForms phone-style client; both are thin clients with zero business logic

Our app is **Subak**, named after Bali's cooperative rice-terrace water system: people working together to keep the island clean. Photograph a dirty spot and it appears on the island map, join a clean-up event, earn the points the organizer set, and rise through five Balinese tiers (Canang, Penjor, Subak, Barong, Naga Basuki).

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

**3. Open the app**

Open `http://localhost:8080/` in a browser. The backend serves the Subak web app (phone, tablet and desktop layouts) from `frontend/web/`; it is the only frontend. On Windows, `Run Knights of Bali.bat` does steps 1-3 for you; on macOS, `Run Subak.command`.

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

**5. Shared data between users (Supabase, on by default)**

Every computer running the app syncs with the team's Supabase project (public URL + key in `config.example.txt`), so all users share one map, event list and leaderboard; changes from other machines appear within about 5 seconds. It keeps working offline and catches up when the network returns. Profile pictures, event points/status, streaks and event posters need the extra columns from `docs/supabase/migration-subak.sql` (run once in the Supabase SQL Editor). To turn sync off, put `SUPABASE_URL=` in `config.txt`. Details: `docs/supabase/setup.md`.

**6. Install on a phone and use offline (optional, for demos)**

Subak is an installable web app (`manifest.webmanifest` + service worker `sw.js`). After one visit it keeps the app and the last data it showed, so it still opens offline. Phones only install it over HTTPS, so expose the local server through a free Cloudflare quick tunnel:

```
brew install cloudflared
cloudflared tunnel --url http://localhost:8080
```

Open the printed `https://…trycloudflare.com` address on the phone, then choose **Install the app** in the avatar menu (Android) or **Share → Add to Home Screen** (iPhone). The address is public while the tunnel runs: stop it with Ctrl+C after the demo.

Notes:
- `data/*.txt` is created automatically on first save and is gitignored, so the repository always starts from a clean state.
- Web app details: `frontend/web/README.md`. The interface is available in English, Bahasa Melayu, 中文 and தமிழ் (picker next to the avatar, top left).
- A fresh clone has no accounts (`data/` is gitignored): register in the app first, or set up the demo accounts as described in `README.txt`.
