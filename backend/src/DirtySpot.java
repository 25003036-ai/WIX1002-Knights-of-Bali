// ==================== 8. DirtySpot.java ====================
// Written by Member 1 (Data Model Architect).
// A location that a volunteer reported as dirty. It tracks who
// reported it, whether it is still dirty or already cleaned,
// and the photo evidence.
//
// The photo is stored as a FILE NAME inside data/photos/, never as an
// absolute Windows path: another user's machine can then download it
// through /api/photo?name=... .
public class DirtySpot extends BaliSpot {
    // Extra fields only dirty spots have.
    private String reportedByUserId;  // who reported this dirty place
    private String status;            // "PENDING" (dirty) or "CLEANED"
    private String evidencePhotoPath; // file name in data/photos/ ("" = none)

    // Constructor forwards shared data to super(...), then stores
    // the dirty-spot-specific fields in this subclass.
    public DirtySpot(String spotId, String areaName, String description,
                     String reportedByUserId, String status, String evidencePhotoPath,
                     double latitude, double longitude) {
        super(spotId, areaName, description, latitude, longitude);
        this.reportedByUserId = reportedByUserId;
        this.status = status;
        this.evidencePhotoPath = evidencePhotoPath;
    }

    // ---- Getters for the dirty-spot-specific fields ----
    public String getReportedByUserId() { return reportedByUserId; }
    public String getStatus() { return status; }
    // Kept under the old name so Member 2 and Member 3 code keeps working;
    // the value is now a portable file name, not a Windows path.
    public String getEvidencePhotoPath() { return evidencePhotoPath; }

    // Marks this spot as cleaned and stores the new proof photo.
    public void markAsCleaned(String photoFileName) {
        this.status = "CLEANED";
        this.evidencePhotoPath = photoFileName;
    }

    // This spot's type code is "DIRTY".
    @Override
    public String getSpotType() { return "DIRTY"; }

    // A short human-readable status line shown in the app.
    @Override
    public String getStatusSummary() {
        return "Status: " + status + " (Reported by: " + reportedByUserId + ")";
    }

    // One pipe-separated line for spots.txt:
    //   DIRTY|SpotID|Area|Desc|Reporter|Status|Photo|lat|lng   (9 fields)
    // The empty photo field for a fresh report is kept by split("\\|", -1)
    // in FileManager, so the coordinates stay at indexes 7 and 8.
    @Override
    public String toFileString() {
        return "DIRTY|" + getSpotId() + "|" + getAreaName() + "|" + getDescription()
                + "|" + reportedByUserId + "|" + status + "|" + evidencePhotoPath
                + "|" + coord(getLatitude()) + "|" + coord(getLongitude());
    }
}
