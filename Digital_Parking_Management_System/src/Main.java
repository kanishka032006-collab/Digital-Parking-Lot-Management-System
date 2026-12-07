import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/** Menu-driven console application. */
public class Main {

    /** One menu action that may touch the database. */
    private interface Action {
        void run() throws SQLException;
    }

    private final ConsoleUI ui = new ConsoleUI();
    private final ParkingService service = new ParkingService();
    private final VehicleDAO vehicleDAO = new VehicleDAO();
    private final ParkingRecordDAO recordDAO = new ParkingRecordDAO();
    private final ReservationDAO reservationDAO = new ReservationDAO();
    private final PaymentDAO paymentDAO = new PaymentDAO();
    private final ParkingRateDAO rateDAO = new ParkingRateDAO();

    public static void main(String[] args) {
        try {
            Class.forName("org.sqlite.JDBC");
            DatabaseConnection.initializeDatabase();
        } catch (ClassNotFoundException e) {
            System.out.println("[ERROR] SQLite JDBC driver not found. Run setup_jdbc.bat, then run.bat.");
            System.exit(1);
        } catch (SQLException e) {
            System.out.println("[ERROR] Could not open the database: " + e.getMessage());
            System.exit(1);
        }
        new Main().start();
    }

    private void start() {
        try {
            while (true) {
                int choice = ui.menu("DIGITAL PARKING LOT MANAGEMENT SYSTEM", "Exit",
                        "Parking Slot Management", "Vehicle Management", "Vehicle Entry", "Vehicle Exit",
                        "Parking Fees and Payments", "Parking Reservations", "Reports");
                switch (choice) {
                    case 1: slotMenu(); break;
                    case 2: vehicleMenu(); break;
                    case 3: perform(this::vehicleEntry); break;
                    case 4: perform(this::vehicleExit); break;
                    case 5: feeMenu(); break;
                    case 6: reservationMenu(); break;
                    case 7: reportMenu(); break;
                    default:
                        ui.line("Thank you. Goodbye!");
                        return;
                }
            }
        } catch (ConsoleUI.InputClosedException e) {
            ui.line("");
            ui.info("Input closed. Exiting.");
        }
    }

    /** Runs an action and turns every failure into a readable message. */
    private void perform(Action action) {
        try {
            action.run();
        } catch (ConsoleUI.CancelledException e) {
            ui.info("Operation cancelled.");
        } catch (ConsoleUI.InputClosedException e) {
            throw e;
        } catch (ParkingService.RuleException e) {
            ui.error(e.getMessage());
        } catch (SQLException e) {
            ui.error("Database error, nothing was changed: " + e.getMessage());
        } catch (RuntimeException e) {
            ui.error("Unexpected error: " + e);
        }
    }

    private void formHint() {
        ui.line("(Type :q at any prompt to cancel.)");
    }

    private String readRegNo() {
        return Vehicle.normalize(ui.readMatching("Registration number", null,
                "[A-Za-z0-9]([ -]?[A-Za-z0-9]){3,11}", "Enter 4-12 letters and digits, e.g. MH12AB1234."));
    }

    // ================================================================ slots

    private void slotMenu() {
        while (true) {
            switch (ui.menu("PARKING SLOT MANAGEMENT", "Back", "Add Parking Slot", "Display All Slots",
                    "Update Slot", "Delete Slot", "Display Available Slots", "Display Occupied Slots")) {
                case 1: perform(this::addSlot); break;
                case 2: perform(() -> showSlots(null)); break;
                case 3: perform(this::updateSlot); break;
                case 4: perform(this::deleteSlot); break;
                case 5: perform(() -> showSlots(ParkingSlot.AVAILABLE)); break;
                case 6: perform(() -> showSlots(ParkingSlot.OCCUPIED)); break;
                default: return;
            }
        }
    }

    private static final String CODE_REGEX = "[A-Za-z0-9][A-Za-z0-9-]{0,9}";
    private static final String CODE_HELP = "Enter 1-10 letters, digits or hyphens, e.g. C01.";

    private void addSlot() throws SQLException {
        formHint();
        String code = ui.readMatching("Slot code (e.g. C01)", null, CODE_REGEX, CODE_HELP);
        int id = service.addSlot(code, ui.readType(null));
        ui.success("Slot " + code.toUpperCase() + " added with slot ID " + id + ".");
    }

    private void updateSlot() throws SQLException {
        formHint();
        showSlots(null);
        ParkingSlot s = service.getSlot(ui.readId("Slot ID"));
        ui.line("Press Enter to keep the value shown in [brackets].");
        String code = ui.readMatching("Slot code", s.getCode(), CODE_REGEX, CODE_HELP);
        String type = ui.readType(s.getType());
        String inService = ui.readMatching("In service? y/n", s.isInService() ? "y" : "n", "[yYnN]",
                "Please type y or n.");
        service.updateSlot(s.getId(), code, type, inService.equalsIgnoreCase("y"));
        ui.success("Slot updated.");
    }

    private void deleteSlot() throws SQLException {
        formHint();
        showSlots(null);
        ParkingSlot s = service.getSlot(ui.readId("Slot ID"));
        if (!ui.confirm("Delete slot " + s.getCode() + "?")) {
            ui.info("Nothing deleted.");
            return;
        }
        boolean removed = service.deleteSlot(s.getId());
        ui.success(removed ? "Slot deleted." : "Slot deleted. Its past records are kept.");
    }

    /** Lists slots; status null means all. */
    private void showSlots(String status) throws SQLException {
        List<String[]> rows = new ArrayList<>();
        int[] counts = new int[4];
        for (ParkingSlot s : service.listSlots()) {
            counts[ParkingSlot.AVAILABLE.equals(s.getStatus()) ? 0
                    : ParkingSlot.OCCUPIED.equals(s.getStatus()) ? 1
                    : ParkingSlot.RESERVED.equals(s.getStatus()) ? 2 : 3]++;
            if (status == null || status.equals(s.getStatus())) {
                rows.add(new String[] {String.valueOf(s.getId()), s.getCode(), s.getType(), s.getStatus(),
                        s.getOccupiedBy() == null ? "-" : s.getOccupiedBy()});
            }
        }
        ui.table(new String[] {"Slot ID", "Code", "Type", "Status", "Vehicle"}, rows);
        ui.line("Available: " + counts[0] + " | Occupied: " + counts[1] + " | Reserved: " + counts[2]
                + " | Out of service: " + counts[3]);
    }

    // ================================================================ vehicles

    private void vehicleMenu() {
        while (true) {
            switch (ui.menu("VEHICLE MANAGEMENT", "Back", "Register Vehicle", "Search by Registration Number",
                    "Display Registered Vehicles", "Vehicle Parking History", "Update Vehicle Details")) {
                case 1: perform(this::registerVehicle); break;
                case 2: perform(this::searchVehicle); break;
                case 3: perform(() -> showVehicles(DatabaseConnection.query(vehicleDAO::findAll))); break;
                case 4: perform(this::vehicleHistory); break;
                case 5: perform(this::updateVehicle); break;
                default: return;
            }
        }
    }

    private static final String NAME_REGEX = "|[\\p{L}][\\p{L}\\p{M} .'-]{0,49}";
    private static final String NAME_HELP = "Use letters, spaces, . ' or - only.";
    private static final String PHONE_REGEX = "|[0-9]{10}";
    private static final String PHONE_HELP = "Phone number must be exactly 10 digits.";

    private void registerVehicle() throws SQLException {
        formHint();
        String reg = readRegNo();
        String type = ui.readType(null);
        String owner = ui.readMatching("Owner name (Enter to skip)", null, NAME_REGEX, NAME_HELP);
        String phone = ui.readMatching("Owner phone (Enter to skip)", null, PHONE_REGEX, PHONE_HELP);
        Vehicle v = service.registerVehicle(reg, type, owner, phone);
        ui.success("Vehicle " + v.getRegNo() + " registered.");
    }

    private void updateVehicle() throws SQLException {
        formHint();
        Vehicle v = service.findVehicle(readRegNo());
        if (v == null) {
            ui.error("Vehicle is not registered.");
            return;
        }
        ui.line("Press Enter to keep the value shown in [brackets].");
        String type = ui.readType(v.getType());
        String owner = ui.readMatching("Owner name", v.getOwnerName(), NAME_REGEX, NAME_HELP);
        String phone = ui.readMatching("Owner phone", v.getOwnerPhone(), PHONE_REGEX, PHONE_HELP);
        service.updateVehicle(v.getRegNo(), type, owner, phone);
        ui.success("Vehicle updated.");
    }

    private void searchVehicle() throws SQLException {
        formHint();
        String text = ui.readMatching("Registration number (full or part)", null, "[A-Za-z0-9 -]*[A-Za-z0-9][A-Za-z0-9 -]*",
                "Enter letters or digits.");
        showVehicles(DatabaseConnection.query(con -> vehicleDAO.search(con, text)));
    }

    private void showVehicles(List<Vehicle> list) throws SQLException {
        List<String[]> rows = new ArrayList<>();
        for (Vehicle v : list) {
            ParkingRecord open = DatabaseConnection.query(con -> recordDAO.findParkedByRegNo(con, v.getRegNo()));
            rows.add(new String[] {v.getRegNo(), v.getType(),
                    v.getOwnerName().isEmpty() ? "-" : v.getOwnerName(),
                    v.getOwnerPhone().isEmpty() ? "-" : v.getOwnerPhone(),
                    v.getRegisteredAt(), open == null ? "-" : open.slotCode});
        }
        ui.table(new String[] {"Reg. No", "Type", "Owner", "Phone", "Registered At", "Parked In"}, rows);
    }

    private void vehicleHistory() throws SQLException {
        formHint();
        Vehicle v = service.findVehicle(readRegNo());
        if (v == null) {
            ui.error("Vehicle is not registered.");
            return;
        }
        ui.line("Parking history of " + v.getRegNo() + " (" + v.getType() + "):");
        showRecords(DatabaseConnection.query(con -> recordDAO.findByVehicle(con, v.getId())));
    }

    private void showRecords(List<ParkingRecord> list) {
        List<String[]> rows = new ArrayList<>();
        for (ParkingRecord r : list) {
            boolean out = ParkingRecord.EXITED.equals(r.status);
            rows.add(new String[] {r.ticketNo, r.regNo, r.slotCode, ParkingRecord.format(r.entryTime),
                    out ? ParkingRecord.format(r.exitTime) : "-",
                    out ? ParkingRecord.formatDuration(r.durationMinutes) : "-",
                    out ? ConsoleUI.money(r.totalPaise) : "-", r.status});
        }
        ui.table(new String[] {"Ticket ID", "Reg. No", "Slot", "Entry", "Exit", "Duration", "Fee", "Status"}, rows);
    }

    // ================================================================ entry and exit

    private void vehicleEntry() throws SQLException {
        ui.heading("VEHICLE ENTRY");
        formHint();
        String reg = readRegNo();
        Vehicle v = service.findVehicle(reg);
        String type;
        if (v == null) {
            ui.info("New vehicle. It will be registered with this entry.");
            type = ui.readType(null);
        } else {
            type = v.getType();
            ui.info("Registered " + type + " found.");
        }
        ParkingRecord r = service.enter(reg, type);
        ui.success("Vehicle parked.");
        ui.heading("PARKING TICKET");
        ui.field("Ticket ID", r.ticketNo);
        ui.field("Registration No", r.regNo);
        ui.field("Vehicle type", r.vehicleType);
        ui.field("Slot", r.slotCode + (r.reservationId == null ? "" : "  (reservation #" + r.reservationId + ")"));
        ui.field("Entry time", ParkingRecord.format(r.entryTime));
        ui.field("Rate per hour", ConsoleUI.money(r.hourlyPaise));
        ui.field("Free period", r.graceMinutes + " minutes");
        ui.separator();
        ui.line("  Please keep this ticket until you leave.");
    }

    private void vehicleExit() throws SQLException {
        ui.heading("VEHICLE EXIT");
        formHint();
        String key = ui.readText("Ticket ID or registration number", 30);
        ParkingRecord r = service.findOpenVisit(key);
        boolean byTicket = key.trim().toUpperCase().startsWith("TKT-");
        boolean lost = !byTicket && ui.confirm("Has the driver LOST the ticket?");
        LocalDateTime exit = service.now();
        service.calculateFee(r, exit, lost);
        printBill("PARKING BILL", r, null);
        if (!ui.confirm("Collect payment and check out?")) {
            ui.info("Exit not recorded. The vehicle is still parked.");
            return;
        }
        String method = null;
        String reference = null;
        if (r.totalPaise > 0) {
            ui.line("  1. Cash   2. UPI   3. Card");
            String m = ui.readMatching("Payment method (1-3)", null, "[123]", "Please type 1, 2 or 3.");
            method = m.equals("1") ? Payment.CASH : m.equals("2") ? Payment.UPI : Payment.CARD;
            if (!method.equals(Payment.CASH)) {
                reference = ui.readMatching("Transaction reference", null, "[A-Za-z0-9]{6,35}",
                        "Reference must be 6-35 letters or digits.");
            }
        }
        ParkingRecord done = service.checkout(r.ticketNo, exit, lost, method, reference);
        ui.success("Checkout complete. Slot " + done.slotCode + " has been released.");
        printReceipt(done);
    }

    private void printReceipt(ParkingRecord r) throws SQLException {
        Payment p = DatabaseConnection.query(con -> paymentDAO.findByRecordId(con, r.id));
        printBill("PARKING RECEIPT", r, p);
        ui.line("  Thank you. Drive safely!");
    }

    private void printBill(String title, ParkingRecord r, Payment payment) {
        ui.heading(title);
        ui.field("Ticket ID", r.ticketNo);
        ui.field("Registration No", r.regNo + " (" + r.vehicleType + ")");
        ui.field("Slot", r.slotCode);
        ui.field("Entry time", ParkingRecord.format(r.entryTime));
        ui.field("Exit time", ParkingRecord.format(r.exitTime));
        ui.field("Duration", ParkingRecord.formatDuration(r.durationMinutes));
        ui.field("Rate per hour", ConsoleUI.money(r.hourlyPaise));
        ui.separator();
        ui.field("Parking fee", ConsoleUI.money(r.parkingFeePaise));
        ui.field("Extra charges", ConsoleUI.money(r.extraFeePaise));
        ui.field("AMOUNT PAYABLE", ConsoleUI.money(r.totalPaise));
        if (title.endsWith("RECEIPT")) {
            ui.field("Payment", payment == null ? "No charge"
                    : payment.getMethod() + (payment.getReferenceNo() == null ? "" : " " + payment.getReferenceNo())
                    + " - PAID");
        }
        ui.separator();
    }

    // ================================================================ fees and payments

    private void feeMenu() {
        while (true) {
            switch (ui.menu("PARKING FEES AND PAYMENTS", "Back", "View Parking Rates", "Configure Rates",
                    "Estimate a Parking Fee", "Payment History", "Reprint Receipt")) {
                case 1: perform(this::showRates); break;
                case 2: perform(this::configureRate); break;
                case 3: perform(this::estimateFee); break;
                case 4: perform(this::showPayments); break;
                case 5: perform(() -> {
                    formHint();
                    printReceipt(service.findReceipt(ui.readText("Ticket ID", 30)));
                }); break;
                default: return;
            }
        }
    }

    private void showRates() throws SQLException {
        List<String[]> rows = new ArrayList<>();
        for (ParkingRate r : DatabaseConnection.query(rateDAO::findAll)) {
            rows.add(new String[] {r.getType(), ConsoleUI.money(r.getHourlyPaise()), r.getGraceMinutes() + " min",
                    ConsoleUI.money(r.getOvernightPaise()), ConsoleUI.money(r.getLostTicketPaise())});
        }
        ui.table(new String[] {"Type", "Per Hour", "Free Period", "Per Night", "Lost Ticket"}, rows);
    }

    private void configureRate() throws SQLException {
        formHint();
        showRates();
        ParkingRate old = service.getRate(ui.readType(null));
        ui.line("Press Enter to keep the value shown in [brackets].");
        long hourly = ui.readMoney("Rate per hour (Rs.)", old.getHourlyPaise());
        int grace = Integer.parseInt(ui.readMatching("Free period in minutes (0-120)",
                String.valueOf(old.getGraceMinutes()), "[0-9]{1,2}|1[01][0-9]|120", "Enter a number from 0 to 120."));
        long night = ui.readMoney("Extra charge per night (Rs.)", old.getOvernightPaise());
        long lost = ui.readMoney("Lost ticket charge (Rs.)", old.getLostTicketPaise());
        service.updateRate(new ParkingRate(old.getType(), hourly, grace, night, lost));
        ui.success("Rates saved. Vehicles already parked keep the rates from their entry.");
    }

    private void estimateFee() throws SQLException {
        formHint();
        ParkingRate rate = service.getRate(ui.readType(null));
        int minutes = Integer.parseInt(ui.readMatching("Parking time in minutes", null, "[0-9]{1,5}",
                "Enter minutes as a whole number (up to 99999)."));
        ParkingRecord r = new ParkingRecord();
        r.entryTime = service.now().toLocalDate().atStartOfDay();
        r.hourlyPaise = rate.getHourlyPaise();
        r.graceMinutes = rate.getGraceMinutes();
        r.overnightPaise = rate.getOvernightPaise();
        service.calculateFee(r, r.entryTime.plusMinutes(minutes), false);
        ui.field("Duration", ParkingRecord.formatDuration(minutes));
        ui.field("Estimated amount", ConsoleUI.money(r.totalPaise));
        ui.line("  Estimate assumes entry at 00:00, so nights are counted from midnight.");
    }

    private void showPayments() throws SQLException {
        List<String[]> rows = new ArrayList<>();
        for (Payment p : DatabaseConnection.query(paymentDAO::findAll)) {
            rows.add(new String[] {String.valueOf(p.getId()), p.getTicketNo(), p.getRegNo(),
                    ConsoleUI.money(p.getAmountPaise()), p.getMethod(),
                    p.getReferenceNo() == null ? "-" : p.getReferenceNo(), p.getPaidAt()});
        }
        ui.table(new String[] {"ID", "Ticket ID", "Reg. No", "Amount", "Method", "Reference", "Paid At"}, rows);
    }

    // ================================================================ reservations

    private void reservationMenu() {
        while (true) {
            switch (ui.menu("PARKING RESERVATIONS", "Back", "Reserve a Slot", "View Reservations",
                    "Check Slot Availability", "Cancel Reservation")) {
                case 1: perform(this::reserve); break;
                case 2: perform(this::showReservations); break;
                case 3: perform(this::checkAvailability); break;
                case 4: perform(this::cancelReservation); break;
                default: return;
            }
        }
    }

    private void reserve() throws SQLException {
        formHint();
        String reg = readRegNo();
        Vehicle v = service.findVehicle(reg);
        if (v == null) {
            ui.error("Register the vehicle first (Vehicle Management).");
            return;
        }
        LocalDateTime start = ui.readDateTime("Start");
        LocalDateTime end = ui.readDateTime("End");
        List<ParkingSlot> free = service.freeSlotsFor(v.getType(), start, end);
        if (free.isEmpty()) {
            ui.error("No " + v.getType() + " slot is free for that period.");
            return;
        }
        showFree(free);
        int slotId = ui.readId("Slot ID to reserve");
        Reservation r = service.reserve(reg, slotId, start, end);
        ui.success("Reservation #" + r.getId() + " confirmed: slot " + r.getSlotCode() + " for " + r.getRegNo() + ".");
    }

    private void checkAvailability() throws SQLException {
        formHint();
        String type = ui.readType(null);
        LocalDateTime start = ui.readDateTime("Start");
        LocalDateTime end = ui.readDateTime("End");
        showFree(service.freeSlotsFor(type, start, end));
    }

    private void showFree(List<ParkingSlot> free) {
        List<String[]> rows = new ArrayList<>();
        for (ParkingSlot s : free) {
            rows.add(new String[] {String.valueOf(s.getId()), s.getCode(), s.getType()});
        }
        ui.line("Slots free for the whole period:");
        ui.table(new String[] {"Slot ID", "Code", "Type"}, rows);
    }

    private void showReservations() throws SQLException {
        List<String[]> rows = new ArrayList<>();
        for (Reservation r : DatabaseConnection.query(reservationDAO::findAll)) {
            rows.add(new String[] {String.valueOf(r.getId()), r.getSlotCode(), r.getRegNo(),
                    ParkingRecord.format(r.getStartTime()), ParkingRecord.format(r.getEndTime()),
                    r.displayStatus(service.now())});
        }
        ui.table(new String[] {"ID", "Slot", "Reg. No", "Start", "End", "Status"}, rows);
    }

    private void cancelReservation() throws SQLException {
        formHint();
        showReservations();
        int id = ui.readId("Reservation ID to cancel");
        if (!ui.confirm("Cancel reservation #" + id + "?")) {
            ui.info("Reservation kept.");
            return;
        }
        service.cancelReservation(id);
        ui.success("Reservation #" + id + " cancelled.");
    }

    // ================================================================ reports

    private void reportMenu() {
        while (true) {
            switch (ui.menu("REPORTS", "Back", "Daily Parking Records", "Currently Parked Vehicles",
                    "Available Parking Slots", "Occupied Parking Slots", "Daily Revenue", "Monthly Revenue",
                    "Vehicle Parking History")) {
                case 1: perform(this::dailyRecords); break;
                case 2: perform(() -> showRecords(DatabaseConnection.query(recordDAO::findParked))); break;
                case 3: perform(() -> showSlots(ParkingSlot.AVAILABLE)); break;
                case 4: perform(() -> showSlots(ParkingSlot.OCCUPIED)); break;
                case 5: perform(this::dailyRevenue); break;
                case 6: perform(this::monthlyRevenue); break;
                case 7: perform(this::vehicleHistory); break;
                default: return;
            }
        }
    }

    private void dailyRecords() throws SQLException {
        formHint();
        LocalDate date = ui.readDate("Date", service.now().toLocalDate());
        ui.line("Vehicles that entered or left on " + date + ":");
        showRecords(DatabaseConnection.query(con -> recordDAO.findByDate(con, date)));
    }

    private void dailyRevenue() throws SQLException {
        formHint();
        LocalDate date = ui.readDate("Date", service.now().toLocalDate());
        showRevenue("DAILY REVENUE - " + date, date.toString());
    }

    private void monthlyRevenue() throws SQLException {
        formHint();
        YearMonth month = ui.readMonth("Month", YearMonth.from(service.now()));
        showRevenue("MONTHLY REVENUE - " + month, month.toString());
    }

    private void showRevenue(String title, String prefix) throws SQLException {
        List<String[]> rows = new ArrayList<>();
        long total = 0;
        for (String[] row : DatabaseConnection.query(con -> paymentDAO.revenue(con, prefix))) {
            long paise = Long.parseLong(row[3]);
            total += paise;
            rows.add(new String[] {row[0], row[1], row[2], ConsoleUI.money(paise)});
        }
        ui.heading(title);
        ui.table(new String[] {"Date", "Method", "Payments", "Amount"}, rows);
        ui.field("TOTAL REVENUE", ConsoleUI.money(total));
    }
}
