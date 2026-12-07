import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** SQL for the parking_slots table. Deleted (inactive) slots are never returned. */
public class ParkingSlotDAO {

    /** A slot is shown as RESERVED from this many minutes before a booking starts. */
    public static final int HOLD_MINUTES = 60;

    // The status is calculated on every read, so it can never get out of date.
    private static final String SELECT =
        "SELECT s.id, s.slot_code, s.vehicle_type, s.in_service,"
        + " (SELECT v.reg_no FROM parking_records p JOIN vehicles v ON v.id = p.vehicle_id"
        + "   WHERE p.slot_id = s.id AND p.status = 'PARKED') AS occupied_by,"
        + " EXISTS (SELECT 1 FROM reservations r WHERE r.slot_id = s.id AND r.status = 'BOOKED'"
        + "   AND r.start_time <= ? AND r.end_time > ?) AS held"
        + " FROM parking_slots s WHERE s.active = 1";

    public int insert(Connection con, String code, String type) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "INSERT INTO parking_slots (slot_code, vehicle_type) VALUES (?, ?)")) {
            ps.setString(1, code);
            ps.setString(2, type);
            ps.executeUpdate();
        }
        return DatabaseConnection.lastInsertId(con);
    }

    public List<ParkingSlot> findAll(Connection con, LocalDateTime now) throws SQLException {
        try (PreparedStatement ps = prepare(con, SELECT + " ORDER BY s.vehicle_type, s.slot_code", now)) {
            return read(ps);
        }
    }

    /** Returns null when there is no such slot. */
    public ParkingSlot findById(Connection con, int id, LocalDateTime now) throws SQLException {
        try (PreparedStatement ps = prepare(con, SELECT + " AND s.id = ?", now)) {
            ps.setInt(3, id);
            List<ParkingSlot> list = read(ps);
            return list.isEmpty() ? null : list.get(0);
        }
    }

    public boolean codeExists(Connection con, String code, int excludeId) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "SELECT 1 FROM parking_slots WHERE active = 1 AND slot_code = ? AND id <> ?")) {
            ps.setString(1, code);
            ps.setInt(2, excludeId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public void update(Connection con, int id, String code, String type, boolean inService) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "UPDATE parking_slots SET slot_code = ?, vehicle_type = ?, in_service = ? WHERE id = ?")) {
            ps.setString(1, code);
            ps.setString(2, type);
            ps.setInt(3, inService ? 1 : 0);
            ps.setInt(4, id);
            ps.executeUpdate();
        }
    }

    /** True if any parking record or reservation refers to the slot. */
    public boolean hasHistory(Connection con, int id) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "SELECT 1 FROM parking_records WHERE slot_id = ? UNION ALL "
                + "SELECT 1 FROM reservations WHERE slot_id = ? LIMIT 1")) {
            ps.setInt(1, id);
            ps.setInt(2, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public void deactivate(Connection con, int id) throws SQLException {
        execute(con, "UPDATE parking_slots SET active = 0 WHERE id = ?", id);
    }

    public void delete(Connection con, int id) throws SQLException {
        execute(con, "DELETE FROM parking_slots WHERE id = ?", id);
    }

    private void execute(Connection con, String sql, int id) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    private PreparedStatement prepare(Connection con, String sql, LocalDateTime now) throws SQLException {
        PreparedStatement ps = con.prepareStatement(sql);
        ps.setString(1, ParkingRecord.format(now.plusMinutes(HOLD_MINUTES)));
        ps.setString(2, ParkingRecord.format(now));
        return ps;
    }

    private List<ParkingSlot> read(PreparedStatement ps) throws SQLException {
        List<ParkingSlot> list = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                boolean inService = rs.getInt("in_service") == 1;
                String occupiedBy = rs.getString("occupied_by");
                String status = occupiedBy != null ? ParkingSlot.OCCUPIED
                        : !inService ? ParkingSlot.OUT_OF_SERVICE
                        : rs.getInt("held") == 1 ? ParkingSlot.RESERVED
                        : ParkingSlot.AVAILABLE;
                list.add(new ParkingSlot(rs.getInt("id"), rs.getString("slot_code"),
                        rs.getString("vehicle_type"), inService, status, occupiedBy));
            }
        }
        return list;
    }
}
