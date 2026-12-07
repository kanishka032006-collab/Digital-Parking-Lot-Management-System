import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** SQL for the payments table, including revenue totals. */
public class PaymentDAO {

    private static final String SELECT =
        "SELECT y.id, y.record_id, y.amount_paise, y.method, y.reference_no, y.paid_at, p.ticket_no, v.reg_no"
        + " FROM payments y"
        + " JOIN parking_records p ON p.id = y.record_id"
        + " JOIN vehicles v ON v.id = p.vehicle_id";

    public void insert(Connection con, int recordId, long amountPaise, String method, String reference,
                       String paidAt) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "INSERT INTO payments (record_id, amount_paise, method, reference_no, paid_at)"
                + " VALUES (?, ?, ?, ?, ?)")) {
            ps.setInt(1, recordId);
            ps.setLong(2, amountPaise);
            ps.setString(3, method);
            ps.setString(4, reference);
            ps.setString(5, paidAt);
            ps.executeUpdate();
        }
    }

    public List<Payment> findAll(Connection con) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(SELECT + " ORDER BY y.id")) {
            return read(ps);
        }
    }

    /** Returns null when the visit has no payment. */
    public Payment findByRecordId(Connection con, int recordId) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(SELECT + " WHERE y.record_id = ?")) {
            ps.setInt(1, recordId);
            List<Payment> list = read(ps);
            return list.isEmpty() ? null : list.get(0);
        }
    }

    public boolean referenceExists(Connection con, String reference) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("SELECT 1 FROM payments WHERE reference_no = ?")) {
            ps.setString(1, reference);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /**
     * Revenue rows {period, method, count, paise}. prefix is yyyy-MM-dd for a day
     * or yyyy-MM for a month.
     */
    public List<String[]> revenue(Connection con, String prefix) throws SQLException {
        String sql = "SELECT substr(paid_at, 1, 10) AS day, method, COUNT(*) AS n, SUM(amount_paise) AS total"
                   + " FROM payments WHERE substr(paid_at, 1, ?) = ? GROUP BY day, method ORDER BY day, method";
        List<String[]> rows = new ArrayList<>();
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, prefix.length());
            ps.setString(2, prefix);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new String[] {rs.getString("day"), rs.getString("method"),
                            String.valueOf(rs.getInt("n")), String.valueOf(rs.getLong("total"))});
                }
            }
        }
        return rows;
    }

    private List<Payment> read(PreparedStatement ps) throws SQLException {
        List<Payment> list = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new Payment(rs.getInt("id"), rs.getInt("record_id"), rs.getLong("amount_paise"),
                        rs.getString("method"), rs.getString("reference_no"), rs.getString("paid_at"),
                        rs.getString("ticket_no"), rs.getString("reg_no")));
            }
        }
        return list;
    }
}
