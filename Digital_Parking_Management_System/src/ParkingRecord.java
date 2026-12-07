import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** One visit: the entry ticket, and after exit the charges. */
public class ParkingRecord {
    public static final String PARKED = "PARKED";
    public static final String EXITED = "EXITED";

    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public int id;
    public String ticketNo;
    public int vehicleId;
    public int slotId;
    public Integer reservationId;
    public LocalDateTime entryTime;
    public LocalDateTime exitTime;      // null while parked
    public long hourlyPaise;
    public int graceMinutes;
    public long overnightPaise;
    public long lostTicketPaise;
    public long durationMinutes;
    public long parkingFeePaise;
    public long extraFeePaise;
    public long totalPaise;
    public String status;
    public String regNo;                // joined for display
    public String vehicleType;
    public String slotCode;

    public static String format(LocalDateTime time) {
        return time.format(FORMAT);
    }

    public static LocalDateTime parse(String text) {
        return text == null ? null : LocalDateTime.parse(text, FORMAT);
    }

    public static String formatDuration(long minutes) {
        return (minutes / 60) + "h " + (minutes % 60) + "m";
    }
}
