// ==================== 8. DirtySpot.java ====================
// Written by Member 1 (Data Model Architect).
// A location that a volunteer reported as dirty. It tracks who
// reported it, whether it is still dirty or already cleaned,
// and the path of the evidence photo.
public class DirtySpot extends BaliSpot {
    // Extra fields only dirty spots have.
    private String reportedByUserId;       // who reported this dirty place
    private String status;                 // "PENDING" (dirty) or "CLEANED"
    // Evidence photo: a bare FILE NAME inside data/photos/ (e.g.
    // "EVIDENCE-s002.JPG"), never a full Windows path like
    // "C:\Users\...\a.jpg" - other users could never open that.
    private String evidencePhotoFileName;

    // Constructor forwards shared data to super(...), then stores
    // the dirty-spot-specific fields in this subclass.
    public DirtySpot(String spotId, String areaName, String description,
                     String reportedByUserId, String status, String evidencePhotoFileName,
                     double latitude, double longitude) {
        super(spotId, areaName, description, latitude, longitude);
        this.reportedByUserId = reportedByUserId;
        this.status = status;
        this.evidencePhotoFileName = evidencePhotoFileName;
    }

    // ---- Getters for the dirty-spot-specific fields ----
    // Kept under the old name getEvidencePhotoPath() so Member 2/3 code
    // (BaliEcoManager, FileManager, ConsoleMenu, ApiServer) keeps compiling.
    public String getReportedByUserId() { return reportedByUserId; }
    public String getStatus() { return status; }
    public String getEvidencePhotoPath() { return evidencePhotoFileName; }

    // Marks this spot as cleaned and stores the new proof photo
    // (a bare file name inside data/photos/).
    public void markAsCleaned(String photoFileName) {
        this.status = "CLEANED";
        this.evidencePhotoFileName = photoFileName;
    }

    // This spot's type code is "DIRTY".
    @Override
    public String getSpotType() { return "DIRTY"; }

    // A short human-readable status line shown in the app.
    @Override
    public String getStatusSummary() {
        return "Status: " + status + " (Reported by: " + reportedByUserId + ")";
    }

    // One pipe-separated line for spots.txt. The "DIRTY" prefix
    // tells Member 2's file reader to rebuild this as a DirtySpot.
    // The photo field may be EMPTY for a pending spot (the reader relies
    // on split("\\|", -1) keeping that empty column). The two trailing
    // coordinate fields are appended at the end only, so old 7-field
    // lines still load.
    @Override
    public String toFileString() {
        return "DIRTY|" + getSpotId() + "|" + getAreaName() + "|" + getDescription()
                + "|" + reportedByUserId + "|" + status + "|" + evidencePhotoFileName
                + "|" + coord(getLatitude()) + "|" + coord(getLongitude());
    }

    // Six-decimal text for one coordinate value, e.g. -8.690500.
    // Locale.US keeps the decimal point a "." on every machine so the
    // pipe-delimited line always parses back with Double.parseDouble.
    private String coord(double value) {
        return String.format(java.util.Locale.US, "%.6f", value);
    }
}
