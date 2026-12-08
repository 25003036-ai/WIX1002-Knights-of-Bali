// ==================== 7. BinSpot.java ====================
// Written by Member 1 (Data Model Architect).
// A recycling bin location. It adds one extra field (binCategories)
// on top of the shared BaliSpot data, e.g. "Plastic,Organic".
public class BinSpot extends BaliSpot {
    // Extra field only bins have: the waste categories accepted here.
    private String binCategories;

    // Constructor forwards the shared data to super(...), then
    // keeps the bin-specific field in this subclass (Ch.9).
    public BinSpot(String spotId, String areaName, String description,
                   String binCategories, double latitude, double longitude) {
        super(spotId, areaName, description, latitude, longitude);  // fills the parent's fields first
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

    // One pipe-separated line for spots.txt. The "|NONE" field keeps the
    // column layout identical to DirtySpot lines (a bin has no
    // reportedByUserId), which makes file reading easier. The two
    // trailing coordinate fields are APPENDED at the end only, so old
    // 6-field lines still load (Member 2's reader tolerates both widths).
    @Override
    public String toFileString() {
        return "BIN|" + getSpotId() + "|" + getAreaName() + "|" + getDescription()
                + "|" + binCategories + "|NONE" + "|" + coord(getLatitude()) + "|" + coord(getLongitude());
    }

    // Six-decimal text for one coordinate value, e.g. -8.718000.
    // Locale.US keeps the decimal point a "." on every machine so the
    // pipe-delimited line always parses back with Double.parseDouble.
    private String coord(double value) {
        return String.format(java.util.Locale.US, "%.6f", value);
    }
}
