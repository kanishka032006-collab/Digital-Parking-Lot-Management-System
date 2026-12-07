import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** SQL for the reservations table. Times are stored as text that sorts correctly. */
public class ReservationDAO {

    private static final String SELECT =
        "SELECT r.id, r.slot_id, r.vehicle_id, r.start_time, r.end_time, r.status, s.slot_code, v.reg_no"
        + " FROM reservations r"
        + " JOIN parking_slots s ON s.id = r.slot_id"
        + " JOIN vehicles v ON v.id = r.vehicle_id";

    public int insert(Connection con, int slotId, int vehicleId, LocalDateTime start, LocalDateTime end)
            throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "INSERT INTO reservations (slot_id, vehicle_id, start_time, end_time) VALUES (?, ?, ?, ?)")) {
            ps.setInt(1, slotId);
            ps.setInt(2, vehicleId);
            ps.setString(3, ParkingRecord.format(start));
            ps.setString(4, ParkingRecord.format(end));
            ps.executeUpdate();
        }
        return DatabaseConnection.lastInsertId(con);
    }

    public Reservation findById(Connection con, int id) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(SELECT + " WHERE r.id = ?")) {
            ps.setInt(1, id);
            List<Reservation> list = read(ps);
            return list.isEmpty() ? null : list.get(0);
        }
    }

    public List<Reservation> findAll(Connection con) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(SELECT + " ORDER BY r.start_time, r.id")) {
            return read(ps);
        }
    }

    /** True if a live booking for the slot overlaps the period. Touching ends do not overlap. */
    public boolean slotHasOverlap(Connection con, int slotId, LocalDateTime start, LocalDateTime end)
            throws SQLException {
        return overlap(con, "slot_id", slotId, start, end);
    }

    public boolean vehicleHasOverlap(Connection con, int vehicleId, LocalDateTime start, LocalDateTime end)
            throws SQLException {
        return overlap(con, "vehicle_id", vehicleId, start, end);
    }

    /** A booking this vehicle can check in to: starting by latestStart and not yet over. */
    public Reservation findForArrival(Connection con, int vehicleId, LocalDateTime now,
                                      LocalDateTime latestStart) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(SELECT
                + " WHERE r.vehicle_id = ? AND r.status = 'BOOKED' AND r.start_time <= ? AND r.end_time > ?"
                + " ORDER BY r.start_time LIMIT 1")) {
            ps.setInt(1, vehicleId);
            ps.setString(2, ParkingRecord.format(latestStart));
            ps.setString(3, ParkingRecord.format(now));
            List<Reservation> list = read(ps);
            return list.isEmpty() ? null : list.get(0);
        }
    }

    public boolean slotHasUpcoming(Connection con, int slotId, LocalDateTime now) throws SQLException {
        return upcoming(con, "slot_id", slotId, now);
    }

    public boolean vehicleHasUpcoming(Connection con, int vehicleId, LocalDateTime now) throws SQLException {
        return upcoming(con, "vehicle_id", vehicleId, now);
    }

    public void updateStatus(Connection con, int id, String status) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("UPDATE reservations SET status = ? WHERE id = ?")) {
            ps.setString(1, status);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    // "column" is always one of two fixed names above, never user input.
    private boolean overlap(Connection con, String column, int id, LocalDateTime start, LocalDateTime end)
            throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("SELECT 1 FROM reservations WHERE " + column
                + " = ? AND status = 'BOOKED' AND start_time < ? AND end_time > ?")) {
            ps.setInt(1, id);
            ps.setString(2, ParkingRecord.format(end));
            ps.setString(3, ParkingRecord.format(start));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private boolean upcoming(Connection con, String column, int id, LocalDateTime now) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("SELECT 1 FROM reservations WHERE " + column
                + " = ? AND status = 'BOOKED' AND end_time > ?")) {
            ps.setInt(1, id);
            ps.setString(2, ParkingRecord.format(now));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private List<Reservation> read(PreparedStatement ps) throws SQLException {
        List<Reservation> list = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new Reservation(rs.getInt("id"), rs.getInt("slot_id"), rs.getInt("vehicle_id"),
                        ParkingRecord.parse(rs.getString("start_time")),
                        ParkingRecord.parse(rs.getString("end_time")), rs.getString("status"),
                        rs.getString("slot_code"), rs.getString("reg_no")));
            }
        }
        return list;
    }
}
