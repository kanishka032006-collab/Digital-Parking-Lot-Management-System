import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** SQL for the vehicles table. */
public class VehicleDAO {

    private static final String SELECT =
        "SELECT id, reg_no, vehicle_type, owner_name, owner_phone, registered_at FROM vehicles";

    public int insert(Connection con, Vehicle v) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "INSERT INTO vehicles (reg_no, vehicle_type, owner_name, owner_phone, registered_at)"
                + " VALUES (?, ?, ?, ?, ?)")) {
            ps.setString(1, v.getRegNo());
            ps.setString(2, v.getType());
            ps.setString(3, v.getOwnerName());
            ps.setString(4, v.getOwnerPhone());
            ps.setString(5, v.getRegisteredAt());
            ps.executeUpdate();
        }
        return DatabaseConnection.lastInsertId(con);
    }

    public void update(Connection con, Vehicle v) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "UPDATE vehicles SET vehicle_type = ?, owner_name = ?, owner_phone = ? WHERE id = ?")) {
            ps.setString(1, v.getType());
            ps.setString(2, v.getOwnerName());
            ps.setString(3, v.getOwnerPhone());
            ps.setInt(4, v.getId());
            ps.executeUpdate();
        }
    }

    /** Returns null when the registration number is not known. */
    public Vehicle findByRegNo(Connection con, String regNo) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(SELECT + " WHERE reg_no = ?")) {
            ps.setString(1, Vehicle.normalize(regNo));
            List<Vehicle> list = read(ps);
            return list.isEmpty() ? null : list.get(0);
        }
    }

    /** Vehicles whose registration number contains the given text. */
    public List<Vehicle> search(Connection con, String text) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                SELECT + " WHERE instr(reg_no, ?) > 0 ORDER BY reg_no")) {
            ps.setString(1, Vehicle.normalize(text));
            return read(ps);
        }
    }

    public List<Vehicle> findAll(Connection con) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(SELECT + " ORDER BY id")) {
            return read(ps);
        }
    }

    private List<Vehicle> read(PreparedStatement ps) throws SQLException {
        List<Vehicle> list = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new Vehicle(rs.getInt("id"), rs.getString("reg_no"), rs.getString("vehicle_type"),
                        rs.getString("owner_name"), rs.getString("owner_phone"), rs.getString("registered_at")));
            }
        }
        return list;
    }
}
