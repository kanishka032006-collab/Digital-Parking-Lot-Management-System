/** Charges for one vehicle category. All money is in paise. */
public class ParkingRate {
    private final String type;
    private final long hourlyPaise;
    private final int graceMinutes;
    private final long overnightPaise;
    private final long lostTicketPaise;

    public ParkingRate(String type, long hourlyPaise, int graceMinutes, long overnightPaise,
                       long lostTicketPaise) {
        this.type = type;
        this.hourlyPaise = hourlyPaise;
        this.graceMinutes = graceMinutes;
        this.overnightPaise = overnightPaise;
        this.lostTicketPaise = lostTicketPaise;
    }

    public String getType() { return type; }
    public long getHourlyPaise() { return hourlyPaise; }
    public int getGraceMinutes() { return graceMinutes; }
    public long getOvernightPaise() { return overnightPaise; }
    public long getLostTicketPaise() { return lostTicketPaise; }
}
