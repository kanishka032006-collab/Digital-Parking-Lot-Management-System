import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Business rules. Every check-then-change runs inside one database transaction. */
public class ParkingService {

    /** A request that breaks a business rule. The message is shown to the user. */
    public static class RuleException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public RuleException(String message) {
            super(message);
        }
    }

    /** A vehicle with a booking may check in this many minutes early. */
    public static final int EARLY_ARRIVAL_MINUTES = 30;
    public static final int MIN_RESERVATION_MINUTES = 15;
    public static final int MAX_RESERVATION_HOURS = 24;
    public static final int MAX_ADVANCE_DAYS = 30;

    private final ParkingSlotDAO slots = new ParkingSlotDAO();
    private final VehicleDAO vehicles = new VehicleDAO();
    private final ParkingRecordDAO records = new ParkingRecordDAO();
    private final ReservationDAO reservations = new ReservationDAO();
    private final PaymentDAO payments = new PaymentDAO();
    private final ParkingRateDAO rates = new ParkingRateDAO();
    private final Clock clock;

    public ParkingService() {
        this(Clock.systemDefaultZone());
    }

    /** Tests pass their own clock to simulate the passing of time. */
    public ParkingService(Clock clock) {
        this.clock = clock;
    }

    public LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
    }

    // ---------------------------------------------------------------- slots

    public List<ParkingSlot> listSlots() throws SQLException {
        return DatabaseConnection.query(con -> slots.findAll(con, now()));
    }

    public ParkingSlot getSlot(int id) throws SQLException {
        return DatabaseConnection.query(con -> requireSlot(con, id));
    }

    public int addSlot(String code, String type) throws SQLException {
        String slotCode = checkSlotCode(code);
        checkType(type);
        return DatabaseConnection.transaction(con -> {
            if (slots.codeExists(con, slotCode, 0)) {
                throw new RuleException("Slot " + slotCode + " already exists.");
            }
            return slots.insert(con, slotCode, type);
        });
    }

    public void updateSlot(int id, String code, String type, boolean inService) throws SQLException {
        String slotCode = checkSlotCode(code);
        checkType(type);
        DatabaseConnection.transaction(con -> {
            ParkingSlot slot = requireSlot(con, id);
            if (slots.codeExists(con, slotCode, id)) {
                throw new RuleException("Slot " + slotCode + " already exists.");
            }
            if (!slot.getType().equals(type) || (slot.isInService() && !inService)) {
                requireSlotFree(con, slot);
            }
            slots.update(con, id, slotCode, type, inService);
            return null;
        });
    }

    /** Returns true if removed completely, false if hidden to preserve history. */
    public boolean deleteSlot(int id) throws SQLException {
        return DatabaseConnection.transaction(con -> {
            requireSlotFree(con, requireSlot(con, id));
            if (slots.hasHistory(con, id)) {
                slots.deactivate(con, id);
                return false;
            }
            slots.delete(con, id);
            return true;
        });
    }

    // ---------------------------------------------------------------- vehicles

    public Vehicle findVehicle(String regNo) throws SQLException {
        return DatabaseConnection.query(con -> vehicles.findByRegNo(con, regNo));
    }

    public Vehicle registerVehicle(String regNo, String type, String ownerName, String ownerPhone)
            throws SQLException {
        return DatabaseConnection.transaction(con -> insertVehicle(con, regNo, type, ownerName, ownerPhone));
    }

    public void updateVehicle(String regNo, String type, String ownerName, String ownerPhone) throws SQLException {
        checkType(type);
        checkPhone(ownerPhone);
        DatabaseConnection.transaction(con -> {
            Vehicle v = requireVehicle(con, regNo);
            if (!v.getType().equals(type)) {
                if (records.findParkedByRegNo(con, v.getRegNo()) != null
                        || reservations.vehicleHasUpcoming(con, v.getId(), now())) {
                    throw new RuleException("Cannot change the type while the vehicle is parked or has a booking.");
                }
            }
            vehicles.update(con, new Vehicle(v.getId(), v.getRegNo(), type, ownerName, ownerPhone,
                    v.getRegisteredAt()));
            return null;
        });
    }

    // ---------------------------------------------------------------- entry

    /**
     * Parks a vehicle and issues a ticket. An unknown vehicle is registered first
     * (type is required then). Nothing is saved if no slot can be given.
     */
    public ParkingRecord enter(String regNo, String type) throws SQLException {
        return DatabaseConnection.transaction(con -> {
            LocalDateTime now = now();
            Vehicle v = vehicles.findByRegNo(con, regNo);
            if (v == null) {
                v = insertVehicle(con, regNo, type, "", "");
            }
            ParkingRecord open = records.findParkedByRegNo(con, v.getRegNo());
            if (open != null) {
                throw new RuleException(v.getRegNo() + " is already parked in slot " + open.slotCode
                        + " (ticket " + open.ticketNo + ").");
            }
            Reservation booking = reservations.findForArrival(con, v.getId(), now,
                    now.plusMinutes(EARLY_ARRIVAL_MINUTES));
            ParkingSlot slot = null;
            if (booking != null) {
                ParkingSlot reserved = slots.findById(con, booking.getSlotId(), now);
                if (reserved != null && reserved.isInService() && reserved.getOccupiedBy() == null) {
                    slot = reserved;
                }
            }
            if (slot == null) {
                slot = pickFreeSlot(con, v.getType(), now);
            }
            if (slot == null) {
                throw new RuleException("Parking full: no " + v.getType() + " slot is available.");
            }
            ParkingRate rate = requireRate(con, v.getType());
            ParkingRecord r = new ParkingRecord();
            r.vehicleId = v.getId();
            r.slotId = slot.getId();
            r.reservationId = booking == null ? null : booking.getId();
            r.entryTime = now;
            r.hourlyPaise = rate.getHourlyPaise();
            r.graceMinutes = rate.getGraceMinutes();
            r.overnightPaise = rate.getOvernightPaise();
            r.lostTicketPaise = rate.getLostTicketPaise();
            int id = records.insert(con, r);
            String ticket = String.format(Locale.ROOT, "TKT-%s-%05d",
                    now.format(DateTimeFormatter.BASIC_ISO_DATE), id);
            records.setTicketNo(con, id, ticket);
            if (booking != null) {
                reservations.updateStatus(con, booking.getId(), Reservation.USED);
            }
            return records.findByTicket(con, ticket);
        });
    }

    // ---------------------------------------------------------------- exit and fees

    /** Finds the open visit for a ticket ID or registration number. */
    public ParkingRecord findOpenVisit(String ticketOrRegNo) throws SQLException {
        return DatabaseConnection.query(con -> requireOpen(con, ticketOrRegNo));
    }

    /**
     * Fills in duration and charges on the record, without saving.
     * Grace period free; otherwise every started hour is charged in full.
     */
    public ParkingRecord calculateFee(ParkingRecord r, LocalDateTime exit, boolean lostTicket) {
        if (exit.isBefore(r.entryTime)) {
            throw new RuleException("Exit time is before the entry time. Check the computer clock.");
        }
        long seconds = Duration.between(r.entryTime, exit).getSeconds();
        long minutes = (seconds + 59) / 60;
        long hours = minutes <= r.graceMinutes ? 0 : (minutes + 59) / 60;
        long nights = hours == 0 ? 0
                : ChronoUnit.DAYS.between(r.entryTime.toLocalDate(), exit.toLocalDate());
        r.exitTime = exit;
        r.durationMinutes = minutes;
        r.parkingFeePaise = Math.multiplyExact(hours, r.hourlyPaise);
        r.extraFeePaise = Math.addExact(Math.multiplyExact(nights, r.overnightPaise),
                lostTicket ? r.lostTicketPaise : 0);
        r.totalPaise = Math.addExact(r.parkingFeePaise, r.extraFeePaise);
        return r;
    }

    /**
     * Records exit and payment together, which releases the slot. The exit time is
     * the one used for the quote, so the driver pays exactly the amount shown.
     */
    public ParkingRecord checkout(String ticketNo, LocalDateTime exit, boolean lostTicket,
                                  String method, String reference) throws SQLException {
        return DatabaseConnection.transaction(con -> {
            if (exit.isAfter(now())) {
                throw new RuleException("Exit time cannot be in the future.");
            }
            ParkingRecord r = calculateFee(requireOpen(con, ticketNo), exit, lostTicket);
            String ref = null;
            if (r.totalPaise > 0) {
                if (!Payment.CASH.equals(method) && !Payment.UPI.equals(method) && !Payment.CARD.equals(method)) {
                    throw new RuleException("Payment method must be CASH, UPI or CARD.");
                }
                if (!Payment.CASH.equals(method)) {
                    if (reference == null || !reference.matches("[A-Za-z0-9]{6,35}")) {
                        throw new RuleException("Transaction reference must be 6-35 letters or digits.");
                    }
                    ref = reference.toUpperCase(Locale.ROOT);
                    if (payments.referenceExists(con, ref)) {
                        throw new RuleException("This transaction reference has already been used.");
                    }
                }
            }
            if (!records.close(con, r)) {
                throw new RuleException("Ticket " + ticketNo + " has already been checked out.");
            }
            if (r.totalPaise > 0) {
                payments.insert(con, r.id, r.totalPaise, method, ref, ParkingRecord.format(exit));
            }
            return records.findByTicket(con, r.ticketNo);
        });
    }

    /** A finished visit, for reprinting its receipt. */
    public ParkingRecord findReceipt(String ticketNo) throws SQLException {
        return DatabaseConnection.query(con -> {
            ParkingRecord r = records.findByTicket(con, ticketNo.trim().toUpperCase(Locale.ROOT));
            if (r == null) {
                throw new RuleException("Invalid ticket ID: " + ticketNo);
            }
            if (!ParkingRecord.EXITED.equals(r.status)) {
                throw new RuleException("This vehicle has not exited yet, so there is no receipt.");
            }
            return r;
        });
    }

    public void updateRate(ParkingRate rate) throws SQLException {
        checkType(rate.getType());
        if (rate.getHourlyPaise() < 0 || rate.getOvernightPaise() < 0 || rate.getLostTicketPaise() < 0
                || rate.getGraceMinutes() < 0) {
            throw new RuleException("Parking charges and grace period cannot be negative.");
        }
        if (rate.getGraceMinutes() > 120) {
            throw new RuleException("Grace period cannot be more than 120 minutes.");
        }
        DatabaseConnection.transaction(con -> {
            rates.update(con, rate);
            return null;
        });
    }

    public ParkingRate getRate(String type) throws SQLException {
        return DatabaseConnection.query(con -> requireRate(con, type));
    }

    // ---------------------------------------------------------------- reservations

    public void checkPeriod(LocalDateTime start, LocalDateTime end) {
        // Times are typed to the minute, so allow the current minute.
        if (start.isBefore(now().truncatedTo(ChronoUnit.MINUTES))) {
            throw new RuleException("Reservation cannot start in the past.");
        }
        if (start.isAfter(now().plusDays(MAX_ADVANCE_DAYS))) {
            throw new RuleException("Reservations can be made at most " + MAX_ADVANCE_DAYS + " days ahead.");
        }
        long minutes = Duration.between(start, end).toMinutes();
        if (minutes < MIN_RESERVATION_MINUTES || minutes > MAX_RESERVATION_HOURS * 60L) {
            throw new RuleException("A reservation must last from " + MIN_RESERVATION_MINUTES
                    + " minutes to " + MAX_RESERVATION_HOURS + " hours.");
        }
    }

    /** Slots of a type that can be reserved for the whole period. */
    public List<ParkingSlot> freeSlotsFor(String type, LocalDateTime start, LocalDateTime end) throws SQLException {
        checkType(type);
        checkPeriod(start, end);
        return DatabaseConnection.query(con -> {
            List<ParkingSlot> free = new ArrayList<>();
            for (ParkingSlot s : slots.findAll(con, now())) {
                if (s.getType().equals(type) && reservationProblem(con, s, start, end) == null) {
                    free.add(s);
                }
            }
            return free;
        });
    }

    public Reservation reserve(String regNo, int slotId, LocalDateTime start, LocalDateTime end)
            throws SQLException {
        return DatabaseConnection.transaction(con -> {
            checkPeriod(start, end);
            Vehicle v = requireVehicle(con, regNo);
            ParkingSlot slot = requireSlot(con, slotId);
            if (!slot.getType().equals(v.getType())) {
                throw new RuleException("Slot " + slot.getCode() + " is for " + slot.getType()
                        + ", but the vehicle is a " + v.getType() + ".");
            }
            String problem = reservationProblem(con, slot, start, end);
            if (problem != null) {
                throw new RuleException(problem);
            }
            if (reservations.vehicleHasOverlap(con, v.getId(), start, end)) {
                throw new RuleException(v.getRegNo() + " already has a reservation in that period.");
            }
            int id = reservations.insert(con, slotId, v.getId(), start, end);
            return reservations.findById(con, id);
        });
    }

    public void cancelReservation(int id) throws SQLException {
        DatabaseConnection.transaction(con -> {
            Reservation r = reservations.findById(con, id);
            if (r == null) {
                throw new RuleException("No reservation found with ID " + id + ".");
            }
            String status = r.displayStatus(now());
            if (!Reservation.BOOKED.equals(status)) {
                throw new RuleException("Reservation #" + id + " is " + status + " and cannot be cancelled.");
            }
            reservations.updateStatus(con, id, Reservation.CANCELLED);
            return null;
        });
    }

    // ---------------------------------------------------------------- helpers

    /** Why the slot cannot be reserved for the period, or null if it can. */
    private String reservationProblem(Connection con, ParkingSlot slot, LocalDateTime start, LocalDateTime end)
            throws SQLException {
        if (!slot.isInService()) {
            return "Slot " + slot.getCode() + " is out of service.";
        }
        if (slot.getOccupiedBy() != null
                && start.isBefore(now().plusMinutes(ParkingSlotDAO.HOLD_MINUTES))) {
            return "Slot " + slot.getCode() + " is occupied now. Choose a later time or another slot.";
        }
        if (reservations.slotHasOverlap(con, slot.getId(), start, end)) {
            return "Slot " + slot.getCode() + " is already reserved for part of that period.";
        }
        return null;
    }

    /** First available slot, preferring one with no later booking at all. */
    private ParkingSlot pickFreeSlot(Connection con, String type, LocalDateTime now) throws SQLException {
        ParkingSlot fallback = null;
        for (ParkingSlot s : slots.findAll(con, now)) {
            if (s.getType().equals(type) && ParkingSlot.AVAILABLE.equals(s.getStatus())) {
                if (!reservations.slotHasUpcoming(con, s.getId(), now)) {
                    return s;
                }
                if (fallback == null) {
                    fallback = s;
                }
            }
        }
        return fallback;
    }

    private Vehicle insertVehicle(Connection con, String regNo, String type, String ownerName, String ownerPhone)
            throws SQLException {
        String reg = Vehicle.normalize(regNo);
        if (!reg.matches("[A-Z0-9]{4,12}")) {
            throw new RuleException("Registration number must have 4-12 letters and digits.");
        }
        checkType(type);
        checkPhone(ownerPhone);
        if (vehicles.findByRegNo(con, reg) != null) {
            throw new RuleException("Vehicle " + reg + " is already registered.");
        }
        vehicles.insert(con, new Vehicle(0, reg, type, ownerName, ownerPhone, ParkingRecord.format(now())));
        return vehicles.findByRegNo(con, reg);
    }

    private ParkingRecord requireOpen(Connection con, String ticketOrRegNo) throws SQLException {
        String key = ticketOrRegNo.trim().toUpperCase(Locale.ROOT);
        if (key.startsWith("TKT-")) {
            ParkingRecord r = records.findByTicket(con, key);
            if (r == null) {
                throw new RuleException("Invalid ticket ID: " + key);
            }
            if (!ParkingRecord.PARKED.equals(r.status)) {
                throw new RuleException("Ticket " + key + " has already been checked out and paid.");
            }
            return r;
        }
        ParkingRecord r = records.findParkedByRegNo(con, key);
        if (r == null) {
            throw new RuleException("No parked vehicle found for " + Vehicle.normalize(key) + ".");
        }
        return r;
    }

    private ParkingSlot requireSlot(Connection con, int id) throws SQLException {
        ParkingSlot s = slots.findById(con, id, now());
        if (s == null) {
            throw new RuleException("No parking slot found with ID " + id + ".");
        }
        return s;
    }

    private void requireSlotFree(Connection con, ParkingSlot slot) throws SQLException {
        if (slot.getOccupiedBy() != null) {
            throw new RuleException("Slot " + slot.getCode() + " is occupied.");
        }
        if (reservations.slotHasUpcoming(con, slot.getId(), now())) {
            throw new RuleException("Slot " + slot.getCode() + " has a reservation. Cancel it first.");
        }
    }

    private Vehicle requireVehicle(Connection con, String regNo) throws SQLException {
        Vehicle v = vehicles.findByRegNo(con, regNo);
        if (v == null) {
            throw new RuleException("Vehicle " + Vehicle.normalize(regNo) + " is not registered.");
        }
        return v;
    }

    private ParkingRate requireRate(Connection con, String type) throws SQLException {
        ParkingRate rate = rates.findByType(con, type);
        if (rate == null) {
            throw new RuleException("No parking rate is configured for " + type + ".");
        }
        return rate;
    }

    private static String checkSlotCode(String code) {
        String c = code.trim().toUpperCase(Locale.ROOT);
        if (!c.matches("[A-Z0-9][A-Z0-9-]{0,9}")) {
            throw new RuleException("Slot code must be 1-10 letters, digits or hyphens.");
        }
        return c;
    }

    private static void checkType(String type) {
        if (!Vehicle.CAR.equals(type) && !Vehicle.BIKE.equals(type) && !Vehicle.VAN.equals(type)) {
            throw new RuleException("Vehicle type must be CAR, BIKE or VAN.");
        }
    }

    private static void checkPhone(String phone) {
        if (!phone.isEmpty() && !phone.matches("[0-9]{10}")) {
            throw new RuleException("Phone number must be exactly 10 digits.");
        }
    }
}
