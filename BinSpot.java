// ==================== 7. BinSpot.java ====================
// Written by Member 1 (Data Model Architect).
// A recycling bin location. It adds one extra field (binCategories)
// on top of the shared BaliSpot data, e.g. "Plastic,Organic".
public class BinSpot extends BaliSpot {
    // Extra field only bins have: the waste categories accepted here.
    private String binCategories;

    // Constructor forwards the shared data to super(...), then
    // keeps the bin-specific field in this subclass (Ch.9).
    public BinSpot(String spotId, String areaName, String description, String binCategories) {
        super(spotId, areaName, description);  // fills the parent's fields first
        this.binCategories = binCategories;    // then the child's own field
    }

    // Getter for the bin categories.
    public String getBinCategories() { return binCategories; }

    // This spot's type code is "BIN".
    @Override
    public String getSpotType() { return "BIN"; }

    // A short human-readable status line shown in the app.
    @Override
    public String getStatusSummary() {
        return "Available Bins: " + binCategories;
    }

    // One pipe-separated line for spots.txt. The trailing "|NONE"
    // keeps the column layout identical to DirtySpot lines
    // (a bin has no reportedByUserId), which makes file reading easier.
    @Override
    public String toFileString() {
        return "BIN|" + getSpotId() + "|" + getAreaName() + "|" + getDescription() + "|" + binCategories + "|NONE";
    }
}
