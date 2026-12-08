# Knights of Bali — web frontend

The browser version of the app, served by the Java backend itself. Open
`http://localhost:8080/` and the whole thing runs in the tab — no build
step, no npm, no CORS. The five tabs (Map, Events, Eco, AI, Me) speak the
same pipe protocol as the C# desktop client, so both frontends work
against the same backend at the same time.

## Run it

From the repository root (`WIX1002-Knights-of-Bali`):

**1. Compile the backend** (once, after any Java change)

```
javac -d backend/out backend/src/*.java backend/src/exceptions/*.java
```

**2. Start the server** — keep this window open; it serves both the web
frontend and the `/api/...` endpoints:

```
java -cp backend/out Main
```

The working directory must be the repository root: the server reads and
writes `data/` and `config.txt` relative to where it was started.

**3. Open the app**

```
http://localhost:8080/
```

Sign in with a seeded account (`U001` LOCAL / `U002` ORGANIZER / `U003`
GOV — demo passwords in the root `README.txt`) or register from the
Welcome screen — Java issues the new ID and the app signs you straight
in. Keep the ID and the password the register screen shows: they are the
way back into the account. Signing in to a seeded account for the first
time sets its password (any 6+ characters offered on that first login).

The app remembers the login **token** (24-hour session) in
`localStorage` — never the password. A backend restart or a token past
its 24 hours makes the next authenticated call fail, and the app takes
you back to the Welcome screen with a "session expired" message.

**4. AI Waste Sorter (optional)**

Copy `config.example.txt` to `config.txt` in the repository root and add
`API_KEY=sk-...`. Without it the app still runs — the AI tab shows the
offline Bali sorting rule (`FALLBACK|` reply) and photo verification
answers unsure, which the backend still accepts as a report.

**5. Other devices on the same network (optional)**

Add `SERVER_HOST=0.0.0.0` to `config.txt` and restart the server. Phones
on the same Wi-Fi can then open the app at `http://<this-pc-ip>:8080/`
(find this PC's IP with `ipconfig` on Windows). Without the line, the
server answers only on this machine. With `SERVER_HOST=0.0.0.0` every
state-changing call needs a valid session token (the localhost `userId=`
bypass is off on that bind), and it's plain HTTP, so share it only on
networks you trust — see `docs/DEPLOYMENT.md`.

## What is where

```
frontend/web/
  index.html      the whole app — five tab pages and the auth screens
  css/            app.css (design system), then one file per page family
  js/app.js       router + session; js/api.js the only file that talks to Java
  js/*.js         one file per tab (map, events, eco, ai, me, gov, report)
  assets/         hero.jpg, and the vendored Leaflet 1.9.4 (map tiles come
                  from OpenStreetMap, so the map needs internet)
```

Rules the whole frontend follows (from `AGENTS.md` / `API_CONTRACT.md`):
the page never computes points, levels, badges, capacity or permissions —
every value on screen is echoed from Java's reply text. If the backend is
down, pages show the friendly banner line instead of crashing. Since the
backend serves these files too, "backend down" means the page itself
won't load — start `Main` again and refresh.
