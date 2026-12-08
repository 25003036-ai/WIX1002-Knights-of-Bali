# WIX1002-Knights-of-Bali
Greetings, my liege! We are known as the "Knights of Bali", an ensemble of 4 courageous warriors hailing from the course WIX1002, Universiti Malaya. This is the main repository for our group's web development. All source codes and files are shown with each members contribution.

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

**3. Build and launch the C# desktop GUI**

```
dotnet run --project frontend/KnightsOfBaliUI
```

If .NET 8 was installed for your user only (into `%USERPROFILE%\.dotnet` rather than `C:\Program Files\dotnet`), always start the GUI with `dotnet run` as shown. Running `KnightsOfBaliUI.exe` directly then reports "You must install .NET to run this application", because the app host only searches the shared install folder; setting `DOTNET_ROOT=%USERPROFILE%\.dotnet` also works.

**4. AI Waste Sorter (optional but recommended)**

Copy `config.example.txt` to `config.txt` in the project root and paste an ILMU API key (`API_KEY=sk-...`). `config.txt` is gitignored and must never be committed. Without it, the app still runs and the AI Sorter shows the offline `FALLBACK|` Bali sorting advice.

Notes:
- `data/*.txt` is created automatically on first save and is gitignored, so the repository always starts from a clean state.
- The backend root URL (`http://localhost:8080/`) is not a page by design. Use the GUI, or the `/api/...` endpoints listed in `API_CONTRACT.md`.
