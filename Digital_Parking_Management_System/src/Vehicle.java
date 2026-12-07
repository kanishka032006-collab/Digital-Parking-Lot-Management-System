/** A registered vehicle. */
public class Vehicle {
    public static final String CAR = "CAR";
    public static final String BIKE = "BIKE";
    public static final String VAN = "VAN";

    private final int id;
    private final String regNo;
    private final String type;
    private final String ownerName;
    private final String ownerPhone;
    private final String registeredAt;

    public Vehicle(int id, String regNo, String type, String ownerName, String ownerPhone, String registeredAt) {
        this.id = id;
        this.regNo = regNo;
        this.type = type;
        this.ownerName = ownerName;
        this.ownerPhone = ownerPhone;
        this.registeredAt = registeredAt;
    }

    public int getId() { return id; }
    public String getRegNo() { return regNo; }
    public String getType() { return type; }
    public String getOwnerName() { return ownerName; }
    public String getOwnerPhone() { return ownerPhone; }
    public String getRegisteredAt() { return registeredAt; }

    /** "mh 12-ab 1234" and "MH12AB1234" are the same vehicle. */
    public static String normalize(String regNo) {
        return regNo.replaceAll("[\\s-]", "").toUpperCase(java.util.Locale.ROOT);
    }
}
