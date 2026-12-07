import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** SQL for the parking_rates table. */
public class ParkingRateDAO {

    private static final String SELECT =
        "SELECT vehicle_type, hourly_paise, grace_minutes, overnight_paise, lost_ticket_paise FROM parking_rates";

    public List<ParkingRate> findAll(Connection con) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(SELECT + " ORDER BY vehicle_type")) {
            return read(ps);
        }
    }

    /** Returns null when no rate exists for the type. */
    public ParkingRate findByType(Connection con, String type) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(SELECT + " WHERE vehicle_type = ?")) {
            ps.setString(1, type);
            List<ParkingRate> list = read(ps);
            return list.isEmpty() ? null : list.get(0);
        }
    }

    public void update(Connection con, ParkingRate r) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "UPDATE parking_rates SET hourly_paise = ?, grace_minutes = ?, overnight_paise = ?,"
                + " lost_ticket_paise = ? WHERE vehicle_type = ?")) {
            ps.setLong(1, r.getHourlyPaise());
            ps.setInt(2, r.getGraceMinutes());
            ps.setLong(3, r.getOvernightPaise());
            ps.setLong(4, r.getLostTicketPaise());
            ps.setString(5, r.getType());
            ps.executeUpdate();
        }
    }

    private List<ParkingRate> read(PreparedStatement ps) throws SQLException {
        List<ParkingRate> list = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new ParkingRate(rs.getString("vehicle_type"), rs.getLong("hourly_paise"),
                        rs.getInt("grace_minutes"), rs.getLong("overnight_paise"),
                        rs.getLong("lost_ticket_paise")));
            }
        }
        return list;
    }
}
