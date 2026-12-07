import java.time.LocalDateTime;

/** An advance booking of one slot for one vehicle. */
public class Reservation {
    public static final String BOOKED = "BOOKED";
    public static final String USED = "USED";
    public static final String CANCELLED = "CANCELLED";

    private final int id;
    private final int slotId;
    private final int vehicleId;
    private final LocalDateTime startTime;
    private final LocalDateTime endTime;
    private final String status;
    private final String slotCode;
    private final String regNo;

    public Reservation(int id, int slotId, int vehicleId, LocalDateTime startTime, LocalDateTime endTime,
                       String status, String slotCode, String regNo) {
        this.id = id;
        this.slotId = slotId;
        this.vehicleId = vehicleId;
        this.startTime = startTime;
        this.endTime = endTime;
        this.status = status;
        this.slotCode = slotCode;
        this.regNo = regNo;
    }

    public int getId() { return id; }
    public int getSlotId() { return slotId; }
    public int getVehicleId() { return vehicleId; }
    public LocalDateTime getStartTime() { return startTime; }
    public LocalDateTime getEndTime() { return endTime; }
    public String getStatus() { return status; }
    public String getSlotCode() { return slotCode; }
    public String getRegNo() { return regNo; }

    /** A booking whose time has passed without the vehicle arriving is EXPIRED. */
    public String displayStatus(LocalDateTime now) {
        return BOOKED.equals(status) && !endTime.isAfter(now) ? "EXPIRED" : status;
    }
}
