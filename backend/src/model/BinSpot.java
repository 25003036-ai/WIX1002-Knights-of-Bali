// TEMP STUB (Member 1 will replace)
package model;

public class BinSpot extends BaliSpot {
    private String binCategories;

    public BinSpot(String spotId, String areaName, String description, String binCategories) {
        super(spotId, areaName, description);
        this.binCategories = binCategories;
    }

    @Override
    public String getType() {
        return "BIN";
    }

    public String getBinCategories() { return binCategories; }
}
