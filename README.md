# WIX1002-Knights-of-Bali
Greetings, my liege! We are known as the "Knights of Bali", an ensemble of 4 courageous warriors hailing from the course WIX1002, Universiti Malaya. This is the main repository for our group's web development. All source codes and files are shown with each members contribution.

Our app is **Subak**, named after Bali's cooperative rice-terrace water system: people working together to keep the island clean. Photograph a dirty spot and it appears on the island map, join a clean-up event, earn the points the organizer set, and rise through five Balinese tiers (Canang, Penjor, Subak, Barong, Naga Basuki).

## How to run

Run every command from the project root, in this order.

**1. Compile the Java backend**

```
javac -d backend/out backend/src/*.java backend/src/exceptions/*.java
```

**2. Start the backend** (keep this window open - it serves `http://localhost:8080` and the console menu)

```
java -cp backend/out Main
```

**3. Open the app**

Open `http://localhost:8080/` in a browser. The backend serves the Subak web app (phone, tablet and desktop layouts) from `frontend/web/`; it is the only frontend. On Windows, `Run Knights of Bali.bat` does steps 1-3 for you; on macOS, `Run Subak.command`.

**4. AI Waste Sorter (optional but recommended)**

Copy `config.example.txt` to `config.txt` in the project root and paste an ILMU API key (`API_KEY=sk-...`). `config.txt` is gitignored and must never be committed. Without it, the app still runs and the AI Sorter shows the offline `FALLBACK|` Bali sorting advice.

Notes:
- `data/*.txt` is created automatically on first save and is gitignored, so the repository always starts from a clean state.
- Web app details: `frontend/web/README.md`. The interface is available in English, Bahasa Melayu, 中文 and தமிழ் (picker next to the avatar, top left).
- A fresh clone has no accounts (`data/` is gitignored): register in the app first, or set up the demo accounts as described in `README.txt`.
