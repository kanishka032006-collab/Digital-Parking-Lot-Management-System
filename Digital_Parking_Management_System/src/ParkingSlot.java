/** A parking slot with its current status. */
public class ParkingSlot {
    public static final String AVAILABLE = "AVAILABLE";
    public static final String OCCUPIED = "OCCUPIED";
    public static final String RESERVED = "RESERVED";
    public static final String OUT_OF_SERVICE = "OUT OF SERVICE";

    private final int id;
    private final String code;
    private final String type;
    private final boolean inService;
    private final String status;       // worked out from records and reservations
    private final String occupiedBy;   // registration number, or null

    public ParkingSlot(int id, String code, String type, boolean inService, String status, String occupiedBy) {
        this.id = id;
        this.code = code;
        this.type = type;
        this.inService = inService;
        this.status = status;
        this.occupiedBy = occupiedBy;
    }

    public int getId() { return id; }
    public String getCode() { return code; }
    public String getType() { return type; }
    public boolean isInService() { return inService; }
    public String getStatus() { return status; }
    public String getOccupiedBy() { return occupiedBy; }
}
