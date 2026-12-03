// TEMP STUB (Member 1 will replace)
package model;

public abstract class BaliSpot {
    private String spotId;
    private String areaName;
    private String description;

    protected BaliSpot(String spotId, String areaName, String description) {
        this.spotId = spotId;
        this.areaName = areaName;
        this.description = description;
    }

    public abstract String getType();

    public String getSpotId() { return spotId; }
    public String getAreaName() { return areaName; }
    public String getDescription() { return description; }
}
