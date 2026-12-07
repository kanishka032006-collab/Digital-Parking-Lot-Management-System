import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** SQL for the parking_records table. */
public class ParkingRecordDAO {

    private static final String SELECT =
        "SELECT p.id, p.ticket_no, p.vehicle_id, p.slot_id, p.reservation_id, p.entry_time, p.exit_time,"
        + " p.hourly_paise, p.grace_minutes, p.overnight_paise, p.lost_ticket_paise, p.duration_minutes,"
        + " p.parking_fee_paise, p.extra_fee_paise, p.total_paise, p.status,"
        + " v.reg_no, v.vehicle_type, s.slot_code"
        + " FROM parking_records p"
        + " JOIN vehicles v ON v.id = p.vehicle_id"
        + " JOIN parking_slots s ON s.id = p.slot_id";

    /** Inserts a PARKED record; the ticket number is set afterwards from the new ID. */
    public int insert(Connection con, ParkingRecord r) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "INSERT INTO parking_records (vehicle_id, slot_id, reservation_id, entry_time, hourly_paise,"
                + " grace_minutes, overnight_paise, lost_ticket_paise) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setInt(1, r.vehicleId);
            ps.setInt(2, r.slotId);
            if (r.reservationId == null) {
                ps.setNull(3, Types.INTEGER);
            } else {
                ps.setInt(3, r.reservationId);
            }
            ps.setString(4, ParkingRecord.format(r.entryTime));
            ps.setLong(5, r.hourlyPaise);
            ps.setInt(6, r.graceMinutes);
            ps.setLong(7, r.overnightPaise);
            ps.setLong(8, r.lostTicketPaise);
            ps.executeUpdate();
        }
        return DatabaseConnection.lastInsertId(con);
    }

    public void setTicketNo(Connection con, int id, String ticketNo) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("UPDATE parking_records SET ticket_no = ? WHERE id = ?")) {
            ps.setString(1, ticketNo);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    /** Closes a visit. Returns false if it was already closed. */
    public boolean close(Connection con, ParkingRecord r) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "UPDATE parking_records SET exit_time = ?, duration_minutes = ?, parking_fee_paise = ?,"
                + " extra_fee_paise = ?, total_paise = ?, status = 'EXITED'"
                + " WHERE id = ? AND status = 'PARKED'")) {
            ps.setString(1, ParkingRecord.format(r.exitTime));
            ps.setLong(2, r.durationMinutes);
            ps.setLong(3, r.parkingFeePaise);
            ps.setLong(4, r.extraFeePaise);
            ps.setLong(5, r.totalPaise);
            ps.setInt(6, r.id);
            return ps.executeUpdate() == 1;
        }
    }

    public ParkingRecord findByTicket(Connection con, String ticketNo) throws SQLException {
        return one(con, SELECT + " WHERE p.ticket_no = ?", ticketNo);
    }

    /** The open visit of a vehicle, or null if it is not parked. */
    public ParkingRecord findParkedByRegNo(Connection con, String regNo) throws SQLException {
        return one(con, SELECT + " WHERE v.reg_no = ? AND p.status = 'PARKED'", Vehicle.normalize(regNo));
    }

    public List<ParkingRecord> findParked(Connection con) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                SELECT + " WHERE p.status = 'PARKED' ORDER BY p.entry_time, p.id")) {
            return read(ps);
        }
    }

    /** Visits that entered or left on the given day. */
    public List<ParkingRecord> findByDate(Connection con, LocalDate date) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(SELECT
                + " WHERE substr(p.entry_time, 1, 10) = ? OR substr(p.exit_time, 1, 10) = ? ORDER BY p.id")) {
            ps.setString(1, date.toString());
            ps.setString(2, date.toString());
            return read(ps);
        }
    }

    public List<ParkingRecord> findByVehicle(Connection con, int vehicleId) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(SELECT + " WHERE p.vehicle_id = ? ORDER BY p.id")) {
            ps.setInt(1, vehicleId);
            return read(ps);
        }
    }

    private ParkingRecord one(Connection con, String sql, String value) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, value);
            List<ParkingRecord> list = read(ps);
            return list.isEmpty() ? null : list.get(0);
        }
    }

    private List<ParkingRecord> read(PreparedStatement ps) throws SQLException {
        List<ParkingRecord> list = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                ParkingRecord r = new ParkingRecord();
                r.id = rs.getInt("id");
                r.ticketNo = rs.getString("ticket_no");
                r.vehicleId = rs.getInt("vehicle_id");
                r.slotId = rs.getInt("slot_id");
                int reservation = rs.getInt("reservation_id");   // 0 when NULL
                r.reservationId = reservation == 0 ? null : reservation;
                r.entryTime = ParkingRecord.parse(rs.getString("entry_time"));
                r.exitTime = ParkingRecord.parse(rs.getString("exit_time"));
                r.hourlyPaise = rs.getLong("hourly_paise");
                r.graceMinutes = rs.getInt("grace_minutes");
                r.overnightPaise = rs.getLong("overnight_paise");
                r.lostTicketPaise = rs.getLong("lost_ticket_paise");
                r.durationMinutes = rs.getLong("duration_minutes");
                r.parkingFeePaise = rs.getLong("parking_fee_paise");
                r.extraFeePaise = rs.getLong("extra_fee_paise");
                r.totalPaise = rs.getLong("total_paise");
                r.status = rs.getString("status");
                r.regNo = rs.getString("reg_no");
                r.vehicleType = rs.getString("vehicle_type");
                r.slotCode = rs.getString("slot_code");
                list.add(r);
            }
        }
        return list;
    }
}
