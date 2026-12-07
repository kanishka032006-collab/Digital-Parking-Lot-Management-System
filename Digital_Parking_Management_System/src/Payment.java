/** Money received for one parking ticket. */
public class Payment {
    public static final String CASH = "CASH";
    public static final String UPI = "UPI";
    public static final String CARD = "CARD";

    private final int id;
    private final int recordId;
    private final long amountPaise;
    private final String method;
    private final String referenceNo;   // null for cash
    private final String paidAt;
    private final String ticketNo;      // joined for display
    private final String regNo;

    public Payment(int id, int recordId, long amountPaise, String method, String referenceNo, String paidAt,
                   String ticketNo, String regNo) {
        this.id = id;
        this.recordId = recordId;
        this.amountPaise = amountPaise;
        this.method = method;
        this.referenceNo = referenceNo;
        this.paidAt = paidAt;
        this.ticketNo = ticketNo;
        this.regNo = regNo;
    }

    public int getId() { return id; }
    public int getRecordId() { return recordId; }
    public long getAmountPaise() { return amountPaise; }
    public String getMethod() { return method; }
    public String getReferenceNo() { return referenceNo; }
    public String getPaidAt() { return paidAt; }
    public String getTicketNo() { return ticketNo; }
    public String getRegNo() { return regNo; }
}
