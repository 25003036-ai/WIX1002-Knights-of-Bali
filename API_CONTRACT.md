# API_CONTRACT.md — Java Backend <-> C# Frontend Bridge

Base URL: `http://localhost:8080`
Encoding: URL-encode all query parameter values (`Uri.EscapeDataString` in C#; `URLDecoder.decode(..., UTF_8)` in Java).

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

## Endpoints

| Endpoint & Query Params | Java Method | Success Response | Error / Fallback Example |
| :--- | :--- | :--- | :--- |
| `GET /api/login?userId=U001` | `manager.findUserById()` | `OK\|ROLE\|UserID\|Name\|Points\|Level\|Badge` | `ERROR\|NotFound\|User not found` |
| `GET /api/register?name=...&role=LOCAL` | `manager.registerUser()` | `OK\|U005\|Registered successfully` | `ERROR\|InvalidInput\|Invalid role` |
| `GET /api/leaderboard` | `manager.getLeaderboard()` | Lines: `Rank\|Name\|Role\|Points\|Level\|Badge` | `EMPTY` |
| `GET /api/spots` | `manager.getAllSpotsText()` | Lines: `BIN\|SpotID\|Area\|Desc\|Bins\|NONE\|Lat\|Lng` or `DIRTY\|SpotID\|Area\|Desc\|ReporterID\|Status\|PhotoFileName\|Lat\|Lng` | `EMPTY` |
| `GET /api/addBin?userId=...&area=...&desc=...&bins=...` | `manager.addBinSpot()` | `OK\|S005\|Bin spot added` | `ERROR\|UnauthorizedAccessException\|Only Gov Employees can add bin spots` |
| `GET /api/reportDirty?userId=...&area=...&desc=...` | `manager.reportDirtySpot()` | `OK\|S009\|Dirty spot reported` | `ERROR\|InvalidInput\|Area and description required` |
| `GET /api/cleanSpot?userId=...&spotId=...&photo=...` | `manager.verifyDirtySpot()` | `OK\|Spot marked CLEANED` | `ERROR\|MissingEvidenceException\|Valid .jpg/.png photo path required` / `ERROR\|UnauthorizedAccessException\|...` |
| `GET /api/events` | `manager.getEventsText()` | Lines: `EventID\|Title\|Category\|Date\|MaxCap\|Count\|P1,P2\|Lat\|Lng` | `EMPTY` |
| `GET /api/createEvent?userId=...&title=...&category=...&date=...&maxCap=20` | `manager.createEvent()` | `OK\|E004\|Event created` | `ERROR\|UnauthorizedAccessException\|Only Organizers can create events` |
| `GET /api/joinEvent?userId=...&eventId=...` | `manager.joinEvent()` | `OK\|Joined event!` | `ERROR\|EventFullException\|Event is already full!` / `ERROR\|DuplicateJoinException\|Already joined this event` |
| `GET /api/logTrash?userId=...&eventId=...&type=Plastic&weight=4.5` | `manager.logTrash()` | `OK\|45\|Level 2\|Beach Guardian` | `ERROR\|InvalidTrashInputException\|Weight must be > 0 and <= 500 kg` |
| `GET /api/askAI?item=oily+banana+leaf` | `aiHelper.ask()` | `OK\|Put banana leaf in Green Organic bin...` | `FALLBACK\|AI Sorter is currently offline. General Bali Rule: ...` |