import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Automated tests. Uses a temporary database and a clock the test controls. */
public class SystemTest {

    /** A clock that only moves when told to. */
    private static final class TestClock extends Clock {
        private LocalDateTime time = LocalDateTime.of(2030, 3, 10, 9, 0);

        void set(LocalDateTime t) { time = t; }
        void plusMinutes(long m) { time = time.plusMinutes(m); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return time.toInstant(ZoneOffset.UTC); }
    }

    private interface Op {
        void run() throws Exception;
    }

    private static int passed;
    private static int failed;

    private static void check(String name, boolean ok) {
        if (ok) {
            passed++;
        } else {
            failed++;
        }
        System.out.println((ok ? "PASS  " : "FAIL  ") + name);
    }

    private static void rejected(String name, Op op) {
        try {
            op.run();
            check(name, false);
        } catch (ParkingService.RuleException e) {
            check(name, true);
        } catch (Exception e) {
            System.out.println("      unexpected " + e);
            check(name, false);
        }
    }

    private static void databaseRejects(String name, String sql) {
        try {
            DatabaseConnection.transaction(con -> {
                try (PreparedStatement ps = con.prepareStatement(sql)) {
                    ps.executeUpdate();
                }
                return null;
            });
            check(name, false);
        } catch (SQLException e) {
            check(name, true);
        }
    }

    private static ParkingSlot slot(ParkingService s, int id) throws SQLException {
        return s.getSlot(id);
    }

    private static ParkingRecord exit(ParkingService s, ParkingRecord r, String method, String ref)
            throws SQLException {
        return s.checkout(r.ticketNo, s.now(), false, method, ref);
    }

    public static void main(String[] args) throws Exception {
        Path db = Files.createTempFile("parking_test", ".db");
        System.setProperty("parking.db", db.toString());
        Class.forName("org.sqlite.JDBC");
        DatabaseConnection.initializeDatabase();
        DatabaseConnection.initializeDatabase();

        TestClock clock = new TestClock();
        ParkingService s = new ParkingService(clock);
        VehicleDAO vd = new VehicleDAO();
        ParkingRecordDAO rd = new ParkingRecordDAO();
        PaymentDAO pd = new PaymentDAO();
        ParkingRateDAO rates = new ParkingRateDAO();
        check("default rates created once", DatabaseConnection.query(rates::findAll).size() == 3);

        // Slots
        int c1 = s.addSlot("c01", Vehicle.CAR);
        int c2 = s.addSlot("C02", Vehicle.CAR);
        int b1 = s.addSlot("B01", Vehicle.BIKE);
        int v1 = s.addSlot("V01", Vehicle.VAN);
        int spare = s.addSlot("X99", Vehicle.CAR);
        check("add and display slots", s.listSlots().size() == 5);
        check("unique slot IDs", c1 != c2 && slot(s, c1).getCode().equals("C01"));
        rejected("duplicate slot code", () -> s.addSlot("C01", Vehicle.CAR));
        rejected("invalid category", () -> s.addSlot("T01", "TRUCK"));
        s.updateSlot(spare, "X98", Vehicle.BIKE, false);
        check("update slot", slot(s, spare).getCode().equals("X98")
                && slot(s, spare).getStatus().equals(ParkingSlot.OUT_OF_SERVICE));
        check("delete unused slot", s.deleteSlot(spare) && s.listSlots().size() == 4);
        rejected("unknown slot ID", () -> s.deleteSlot(999));

        // Vehicles
        s.registerVehicle("mh 12-ab 1234", Vehicle.CAR, "Asha Rao", "9876543210");
        check("registration number is normalised", s.findVehicle("MH12AB1234") != null);
        rejected("duplicate registration", () -> s.registerVehicle("MH12AB1234", Vehicle.CAR, "", ""));
        rejected("invalid registration number", () -> s.registerVehicle("!!", Vehicle.CAR, "", ""));
        rejected("invalid phone", () -> s.registerVehicle("MH01AA0001", Vehicle.CAR, "", "123"));
        check("search by part of the number", DatabaseConnection.query(c -> vd.search(c, "ab12")).size() == 1);

        // Entry
        ParkingRecord car1 = s.enter("MH12AB1234", Vehicle.CAR);
        check("entry assigns first free car slot", car1.slotCode.equals("C01"));
        check("ticket ID generated", car1.ticketNo.matches("TKT-20300310-\\d{5}"));
        check("entry time recorded", car1.entryTime.equals(s.now()));
        check("slot shows OCCUPIED", slot(s, c1).getStatus().equals(ParkingSlot.OCCUPIED));
        rejected("same vehicle cannot enter twice", () -> s.enter("mh12ab1234", Vehicle.CAR));
        ParkingRecord car2 = s.enter("MH12CD5678", Vehicle.CAR);
        check("second car gets another slot and unique ticket",
                car2.slotCode.equals("C02") && !car2.ticketNo.equals(car1.ticketNo));
        check("unknown vehicle is registered on entry", s.findVehicle("MH12CD5678") != null);
        rejected("no car slot left", () -> s.enter("MH12EF0000", Vehicle.CAR));
        check("refused entry saves nothing", s.findVehicle("MH12EF0000") == null);
        rejected("cannot delete occupied slot", () -> s.deleteSlot(c1));
        rejected("cannot take occupied slot out of service", () -> s.updateSlot(c1, "C01", Vehicle.CAR, false));
        rejected("cannot change type of parked vehicle",
                () -> s.updateVehicle("MH12AB1234", Vehicle.VAN, "", ""));
        check("currently parked report", DatabaseConnection.query(rd::findParked).size() == 2);

        // Fees
        ParkingRecord q = s.findOpenVisit(car1.ticketNo);
        LocalDateTime in = q.entryTime;
        check("free within grace period", s.calculateFee(q, in.plusMinutes(10), false).totalPaise == 0);
        check("after grace: one full hour", s.calculateFee(q, in.plusMinutes(11), false).totalPaise == 4000);
        check("exactly one hour", s.calculateFee(q, in.plusMinutes(60), false).totalPaise == 4000);
        check("61 minutes is two hours", s.calculateFee(q, in.plusMinutes(61), false).totalPaise == 8000);
        ParkingRecord night = s.calculateFee(q, in.plusDays(1), false);
        check("overnight charge added", night.parkingFeePaise == 96000 && night.extraFeePaise == 10000);
        check("lost ticket charge added", s.calculateFee(q, in.plusMinutes(30), true).totalPaise == 24000);
        rejected("exit before entry (no negative fee)", () -> s.calculateFee(q, in.minusMinutes(1), false));
        rejected("negative rate", () -> s.updateRate(new ParkingRate("CAR", -1, 10, 0, 0)));

        // Rate changes do not affect parked vehicles
        s.updateRate(new ParkingRate("CAR", 5000, 10, 10000, 20000));
        check("rate updated", s.getRate("CAR").getHourlyPaise() == 5000);
        clock.plusMinutes(125);
        check("search by registration number", s.findOpenVisit("MH12AB1234").ticketNo.equals(car1.ticketNo));
        check("search by ticket ID in lower case",
                s.findOpenVisit(car1.ticketNo.toLowerCase()).id == car1.id);
        rejected("invalid ticket ID", () -> s.findOpenVisit("TKT-00000000-99999"));
        rejected("exit of a vehicle that is not parked", () -> s.findOpenVisit("ZZ99ZZ9999"));
        rejected("receipt before exit", () -> s.findReceipt(car1.ticketNo));
        rejected("payment method required", () -> exit(s, car1, null, null));
        rejected("UPI needs a reference", () -> exit(s, car1, Payment.UPI, null));
        rejected("exit time in the future",
                () -> s.checkout(car1.ticketNo, s.now().plusHours(1), false, Payment.CASH, null));
        check("failed checkout leaves vehicle parked", slot(s, c1).getStatus().equals(ParkingSlot.OCCUPIED));
        ParkingRecord done = exit(s, car1, Payment.CASH, null);
        check("duration calculated", done.durationMinutes == 125);
        check("charged at the entry rate: 3 h x 40", done.totalPaise == 12000);
        check("exit time recorded", done.exitTime.equals(s.now()));
        check("slot released", slot(s, c1).getStatus().equals(ParkingSlot.AVAILABLE));
        check("receipt can be reprinted", s.findReceipt(car1.ticketNo).totalPaise == 12000);
        rejected("duplicate checkout", () -> exit(s, car1, Payment.CASH, null));
        databaseRejects("database blocks double payment",
                "INSERT INTO payments (record_id, amount_paise, method, paid_at) VALUES (" + car1.id
                + ", 100, 'CASH', '2030-03-10 12:00:00')");
        exit(s, car2, Payment.UPI, "UPI123456");
        ParkingRecord bike = s.enter("MH14BK1111", Vehicle.BIKE);
        clock.plusMinutes(30);
        rejected("reused transaction reference", () -> exit(s, bike, Payment.UPI, "upi123456"));
        check("bike rate differs", exit(s, bike, Payment.CARD, "CARD998877").totalPaise == 2000);
        ParkingRecord van = s.enter("MH14VN2222", Vehicle.VAN);
        clock.plusMinutes(5);
        check("free exit needs no payment", exit(s, van, null, null).totalPaise == 0);
        check("payment history", DatabaseConnection.query(pd::findAll).size() == 3);
        check("vehicle history", DatabaseConnection.query(
                c -> rd.findByVehicle(c, vd.findByRegNo(c, "MH12AB1234").getId())).size() == 1);
        check("daily records",
                DatabaseConnection.query(c -> rd.findByDate(c, s.now().toLocalDate())).size() == 4);

        // Revenue
        check("daily revenue", sum(DatabaseConnection.query(c -> pd.revenue(c, "2030-03-10"))) == 12000 + 12000 + 2000);
        check("other day has no revenue", DatabaseConnection.query(c -> pd.revenue(c, "2030-03-11")).isEmpty());
        check("monthly revenue", sum(DatabaseConnection.query(c -> pd.revenue(c, "2030-03"))) == 26000);

        // Reservations
        clock.set(LocalDateTime.of(2030, 3, 11, 9, 0));
        LocalDateTime start = s.now().plusHours(3);          // 12:00
        LocalDateTime end = start.plusHours(2);              // 14:00
        Reservation res = s.reserve("MH12AB1234", c1, start, end);
        check("reserve a slot", res.getStatus().equals(Reservation.BOOKED));
        check("reserved slot not offered", s.freeSlotsFor(Vehicle.CAR, start, end).size() == 1);
        rejected("conflicting slot reservation",
                () -> s.reserve("MH12CD5678", c1, start.plusHours(1), end.plusHours(1)));
        rejected("same vehicle, overlapping time", () -> s.reserve("MH12AB1234", c2, start, end));
        rejected("wrong slot type", () -> s.reserve("MH12CD5678", b1, start, end));
        rejected("reservation in the past",
                () -> s.reserve("MH12CD5678", c2, s.now().minusHours(1), s.now().plusHours(1)));
        rejected("end before start", () -> s.reserve("MH12CD5678", c2, end, start));
        rejected("unregistered vehicle", () -> s.reserve("NOPE1234", c2, start, end));
        rejected("cannot delete reserved slot", () -> s.deleteSlot(c1));
        Reservation next = s.reserve("MH12CD5678", c1, end, end.plusHours(1));
        check("back-to-back reservation allowed", next.getId() != res.getId());
        s.cancelReservation(next.getId());
        rejected("cancel twice", () -> s.cancelReservation(next.getId()));
        rejected("cancel unknown reservation", () -> s.cancelReservation(999));

        clock.set(start.minusMinutes(45));
        check("slot shows RESERVED before the booking", slot(s, c1).getStatus().equals(ParkingSlot.RESERVED));
        ParkingRecord walkIn = s.enter("MH20WK3333", Vehicle.CAR);
        check("walk-in is not given the reserved slot", walkIn.slotCode.equals("C02"));
        rejected("walk-in refused when only a reserved slot is left", () -> s.enter("MH20WK4444", Vehicle.CAR));
        clock.set(start.minusMinutes(10));
        ParkingRecord holder = s.enter("MH12AB1234", Vehicle.CAR);
        check("booking holder gets the reserved slot",
                holder.slotCode.equals("C01") && holder.reservationId == res.getId());
        rejected("used reservation cannot be cancelled", () -> s.cancelReservation(res.getId()));
        clock.plusMinutes(60);
        exit(s, holder, Payment.CASH, null);
        exit(s, walkIn, Payment.CASH, null);

        // Reserved slot still occupied when the holder arrives
        ParkingRecord stay = s.enter("MH20WK5555", Vehicle.CAR);
        int takenSlot = stay.slotId;
        Reservation later = s.reserve("MH12CD5678", takenSlot, s.now().plusHours(2), s.now().plusHours(3));
        clock.set(later.getStartTime());
        ParkingRecord moved = s.enter("MH12CD5678", Vehicle.CAR);
        check("holder is moved if the reserved slot is occupied", moved.slotId != takenSlot);
        exit(s, moved, Payment.CASH, null);
        exit(s, stay, Payment.CASH, null);

        Reservation missed = s.reserve("MH12AB1234", c1, s.now().plusHours(1), s.now().plusHours(2));
        clock.plusMinutes(180);
        rejected("expired reservation cannot be cancelled", () -> s.cancelReservation(missed.getId()));
        check("slot free again after expiry", slot(s, c1).getStatus().equals(ParkingSlot.AVAILABLE));

        check("delete slot with history hides it", !s.deleteSlot(v1) && s.listSlots().size() == 3);
        check("its records are kept", s.findReceipt(van.ticketNo).slotCode.equals("V01"));
        rejected("no van slot after deletion", () -> s.enter("MH14VN2222", Vehicle.VAN));

        // Database protection and rollback
        ParkingRecord guard = s.enter("MH20WK6666", Vehicle.CAR);
        databaseRejects("database blocks two vehicles in one slot",
                "INSERT INTO parking_records (vehicle_id, slot_id, entry_time, hourly_paise, grace_minutes,"
                + " overnight_paise, lost_ticket_paise) VALUES (1, " + guard.slotId
                + ", '2030-01-01 00:00:00', 0, 0, 0, 0)");
        databaseRejects("database blocks negative fee", "UPDATE parking_records SET total_paise = -1");
        databaseRejects("foreign keys are enforced",
                "INSERT INTO reservations (slot_id, vehicle_id, start_time, end_time) VALUES (999, 999, 'a', 'b')");
        try {
            DatabaseConnection.transaction(con -> {
                new ParkingSlotDAO().insert(con, "ROLL1", Vehicle.CAR);
                throw new SQLException("simulated failure");
            });
        } catch (SQLException expected) {
            // the insert above must have been undone
        }
        check("failed transaction is rolled back",
                s.listSlots().stream().noneMatch(x -> x.getCode().equals("ROLL1")));
        exit(s, guard, null, null);

        // Many gates at once: 3 free bike slots, 8 bikes arriving together
        s.addSlot("B02", Vehicle.BIKE);
        s.addSlot("B03", Vehicle.BIKE);
        AtomicInteger parked = new AtomicInteger();
        AtomicInteger full = new AtomicInteger();
        List<Thread> gates = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            String reg = "MH50GT000" + i;
            Thread t = new Thread(() -> {
                try {
                    s.enter(reg, Vehicle.BIKE);
                    parked.incrementAndGet();
                } catch (ParkingService.RuleException e) {
                    full.incrementAndGet();
                } catch (SQLException e) {
                    System.out.println("      " + e.getMessage());
                }
            });
            gates.add(t);
            t.start();
        }
        for (Thread t : gates) {
            t.join();
        }
        check("simultaneous entries never share a slot", parked.get() == 3 && full.get() == 5);

        Files.deleteIfExists(db);
        System.out.println();
        System.out.println("Passed: " + passed + "   Failed: " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }

    private static long sum(List<String[]> rows) {
        long total = 0;
        for (String[] row : rows) {
            total += Long.parseLong(row[3]);
        }
        return total;
    }
}
