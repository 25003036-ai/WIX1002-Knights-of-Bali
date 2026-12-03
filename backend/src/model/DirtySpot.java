// TEMP STUB (Member 1 will replace)
package model;

public class DirtySpot extends BaliSpot {
    public static final String PENDING = "PENDING";
    public static final String CLEANED = "CLEANED";

    private String reportedByUserId;
    private String status;
    private String evidencePhotoPath;

    public DirtySpot(String spotId, String areaName, String description,
                     String reportedByUserId, String status, String evidencePhotoPath) {
        super(spotId, areaName, description);
        this.reportedByUserId = reportedByUserId;
        this.status = status;
        this.evidencePhotoPath = evidencePhotoPath == null ? "" : evidencePhotoPath;
    }

    @Override
    public String getType() {
        return "DIRTY";
    }

    public String getReportedByUserId() { return reportedByUserId; }
    public String getStatus() { return status; }
    public String getEvidencePhotoPath() { return evidencePhotoPath; }
    public void setStatus(String status) { this.status = status; }
    public void setEvidencePhotoPath(String path) {
        this.evidencePhotoPath = path == null ? "" : path;
    }
}
