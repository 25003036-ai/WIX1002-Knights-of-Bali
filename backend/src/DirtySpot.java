// ==================== 8. DirtySpot.java ====================
// Written by Member 1 (Data Model Architect).
// A location that a volunteer reported as dirty. It tracks who
// reported it, whether it is still dirty or already cleaned,
// and the path of the evidence photo.
public class DirtySpot extends BaliSpot {
    // Extra fields only dirty spots have.
    private String reportedByUserId;  // who reported this dirty place
    private String status;            // "PENDING" (dirty) or "CLEANED"
    private String evidencePhotoPath; // photo file proving the cleanup

    // Constructor forwards shared data to super(...), then stores
    // the dirty-spot-specific fields in this subclass.
    public DirtySpot(String spotId, String areaName, String description,
                     String reportedByUserId, String status, String evidencePhotoPath) {
        super(spotId, areaName, description);
        this.reportedByUserId = reportedByUserId;
        this.status = status;
        this.evidencePhotoPath = evidencePhotoPath;
    }

    // ---- Getters for the dirty-spot-specific fields ----
    public String getReportedByUserId() { return reportedByUserId; }
    public String getStatus() { return status; }
    public String getEvidencePhotoPath() { return evidencePhotoPath; }

    // Marks this spot as cleaned and stores the new proof photo.
    public void markAsCleaned(String photoPath) {
        this.status = "CLEANED";
        this.evidencePhotoPath = photoPath;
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
    @Override
    public String toFileString() {
        return "DIRTY|" + getSpotId() + "|" + getAreaName() + "|" + getDescription()
                + "|" + reportedByUserId + "|" + status + "|" + evidencePhotoPath;
    }
}
