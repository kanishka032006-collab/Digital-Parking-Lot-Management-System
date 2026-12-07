# Digital Parking Lot Management System

A console application written in Java with an SQLite database for running a parking lot:
slots, vehicles, entry tickets, exit billing, payments, reservations and revenue reports.
It runs in Windows CMD or the VS Code terminal. There is no GUI.

## Quick start (Windows)

1. Install **JDK 11 or newer** (check with `javac -version`).
2. Extract the ZIP and open CMD in the `Digital_Parking_Management_System` folder.
3. Run `run.bat`.

The first run needs internet access to download the SQLite JDBC driver. The program then creates
`parking_management.db` with default rates. **A new database has no slots: add them first.**

## Features

- Car, Bike and Van slots with unique IDs and live status
- Vehicle registration, search and parking history
- Entry with automatic slot assignment and a unique ticket ID
- Exit by ticket ID or registration number, with duration, charges, payment and receipt
- Configurable hourly rates, free period, overnight charge and lost ticket charge
- Reservations with conflict checks and cancellation
- Daily records, parked vehicles, slot reports, daily and monthly revenue
- Protection against double entry, double allocation, double checkout and double payment

## Technologies used

Java (compiled for Java 11+), SQLite, JDBC (`PreparedStatement`, foreign keys, transactions),
Xerial `sqlite-jdbc` 3.54.1.0.

## Software requirements

- Windows 10 or 11
- JDK 11 or newer with `javac` and `java` on `PATH`
- Internet access once, to download the driver (or download it by hand)

## Folder structure

```
Digital_Parking_Management_System\
|-- README.md
|-- setup_jdbc.bat   compile.bat   run.bat   test.bat
|-- lib\README.txt                   where the driver JAR goes
|-- src\
|   |-- Main.java                    menus and screens
|   |-- DatabaseConnection.java      connection, schema, transactions
|   |-- ParkingService.java          business rules
|   |-- ConsoleUI.java               input validation and tables
|   |-- ParkingSlot.java    ParkingSlotDAO.java
|   |-- Vehicle.java        VehicleDAO.java
|   |-- ParkingRecord.java  ParkingRecordDAO.java
|   |-- Reservation.java    ReservationDAO.java
|   |-- Payment.java        PaymentDAO.java
|   `-- ParkingRate.java    ParkingRateDAO.java
|-- sql\schema.sql                   reference copy of the SQL
|-- tests\SystemTest.java            automated tests
`-- docs\sample_output.txt, test_results.txt
```

## Database tables

`parking_management.db` is created automatically in the project folder. You do not need to run
`sql\schema.sql`. Money is stored as whole paise (4000 = Rs. 40.00); times as `yyyy-MM-dd HH:mm:ss`.

| Table | Columns |
|---|---|
| `parking_slots` | id, slot_code, vehicle_type, in_service, active |
| `vehicles` | id, reg_no (unique), vehicle_type, owner_name, owner_phone, registered_at |
| `parking_records` | id, ticket_no (unique), vehicle_id (FK), slot_id (FK), reservation_id (FK), entry_time, exit_time, hourly_paise, grace_minutes, overnight_paise, lost_ticket_paise, duration_minutes, parking_fee_paise, extra_fee_paise, total_paise, status |
| `reservations` | id, slot_id (FK), vehicle_id (FK), start_time, end_time, status |
| `payments` | id, record_id (FK, unique), amount_paise, method, reference_no (unique), paid_at |
| `parking_rates` | vehicle_type (key), hourly_paise, grace_minutes, overnight_paise, lost_ticket_paise |

Unique indexes allow only one parked record per vehicle and per slot. `CHECK` constraints block
negative fees. A slot's status is calculated from records and reservations, not stored.

## JDBC setup

The driver JAR is **not inside the ZIP**.

- **Automatic:** `setup_jdbc.bat` (`run.bat` and `test.bat` call it).
- **Manual:** download
  <https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.54.1.0/sqlite-jdbc-3.54.1.0.jar>
  into `lib\`.

SLF4J is optional for this driver version and is not required.

## Compilation instructions

```bat
compile.bat
```

or by hand:

```bat
if not exist out mkdir out
javac --release 11 -encoding UTF-8 -d out src\*.java
```

**Run `compile.bat` again after editing source files.**

## Execution commands

```bat
run.bat
```

or by hand:

```bat
java -XX:+IgnoreUnrecognizedVMOptions --enable-native-access=ALL-UNNAMED -cp "out;lib\*" Main
```

Tests (use a temporary database): `test.bat`. The last line should read `Passed: 88   Failed: 0`.

In PowerShell (the VS Code default) type `.\run.bat` or `.\test.bat`.

## How to use every menu option

Choose by number; `0` goes back. Type `:q` at a form prompt to cancel. When updating, press Enter
to keep a value.

### Main menu
`1` Slots, `2` Vehicles, `3` Vehicle Entry, `4` Vehicle Exit, `5` Fees and Payments,
`6` Reservations, `7` Reports, `0` Exit.

### 1. Parking Slot Management
| Option | What to do |
|---|---|
| 1 Add Parking Slot | Enter a code such as `C01`, then the category |
| 2 Display All Slots | Shows ID, code, category, status, vehicle and totals |
| 3 Update Slot | Enter the slot ID; change code, category or in-service flag |
| 4 Delete Slot | Enter the slot ID and confirm |
| 5 Display Available Slots | Slots that can take a vehicle now |
| 6 Display Occupied Slots | Slots in use, with the vehicle number |

### 2. Vehicle Management
| Option | What to do |
|---|---|
| 1 Register Vehicle | Number, category, optional owner and phone |
| 2 Search by Registration Number | Enter all or part of the number |
| 3 Display Registered Vehicles | Lists all, showing the slot if parked |
| 4 Vehicle Parking History | Enter the number to see every visit |
| 5 Update Vehicle Details | Correct category, owner or phone |

### 3. Vehicle Entry
Enter the registration number. A new vehicle is asked for its category and registered. A slot is
assigned and the ticket is printed.

### 4. Vehicle Exit
Enter the ticket ID or registration number. If you use the number, you are asked whether the ticket
was lost. Check the bill, confirm, choose Cash, UPI or Card (UPI and Card need a reference), and the
receipt is printed. Answering `n` leaves the vehicle parked.

### 5. Parking Fees and Payments
| Option | What to do |
|---|---|
| 1 View Parking Rates | Current charges for each category |
| 2 Configure Rates | Choose a category and enter hourly rate, free minutes, night and lost ticket charges |
| 3 Estimate a Parking Fee | Choose a category and a number of minutes |
| 4 Payment History | All payments |
| 5 Reprint Receipt | Enter the ticket ID of a completed visit |

### 6. Parking Reservations
| Option | What to do |
|---|---|
| 1 Reserve a Slot | Registered vehicle, start and end (`yyyy-MM-dd HH:mm`), then pick a free slot ID |
| 2 View Reservations | Status: BOOKED, USED, CANCELLED or EXPIRED |
| 3 Check Slot Availability | Category and period; lists slots free throughout |
| 4 Cancel Reservation | Enter the reservation ID and confirm |

### 7. Reports
| Option | Report |
|---|---|
| 1 Daily Parking Records | Visits that entered or left on a date |
| 2 Currently Parked Vehicles | All open tickets |
| 3 Available Parking Slots | Free slots |
| 4 Occupied Parking Slots | Slots in use |
| 5 Daily Revenue | Payments on a date, by method |
| 6 Monthly Revenue | Payments in a month (`yyyy-mm`), by day and method |
| 7 Vehicle Parking History | Visits of one vehicle |

## Business rules

**Charges**
- Stays up to the free period (default 10 minutes) have no parking fee.
- Otherwise every started hour is charged in full, counted from entry.
- The overnight charge is added for each midnight crossed (not within the free period).
- The lost ticket charge is added when the ticket is reported lost.
- Rates are fixed at entry. Changing them affects later entries only.

Default rates:

| Type | Per hour | Per night | Lost ticket |
|---|---|---|---|
| Car | Rs. 40 | Rs. 100 | Rs. 200 |
| Bike | Rs. 20 | Rs. 50 | Rs. 100 |
| Van | Rs. 60 | Rs. 150 | Rs. 300 |

**Reservations**
- Length 15 minutes to 24 hours, up to 30 days ahead.
- A slot shows RESERVED from 60 minutes before the start until the end time.
- The booked vehicle can check in from 30 minutes before the start until the end.
- If the reserved slot is still occupied, the vehicle is given another free slot of its category.
- A booking never used becomes EXPIRED after its end time. There is no booking or no-show fee.

**Slots**
- Walk-ins are not given reserved slots, and slots with no later booking are used first.
- A walk-in has no set leaving time, so it can still be in a slot when a later booking begins.
- A slot cannot be deleted while occupied or booked. A slot with history is hidden, not erased.

## Limitations

- UPI and card payments are only recorded; no payment service is contacted or verified.
- There is no user login.
- Times come from the computer clock.

## Sample output

From a recorded run (full session in `docs\sample_output.txt`):

```
========================================================================
                             PARKING TICKET
========================================================================
  Ticket ID         : TKT-20261205-00001
  Registration No   : MH12AB1234
  Vehicle type      : CAR
  Slot              : C01
  Entry time        : 2026-12-05 15:34:49
  Rate per hour     : Rs. 40.00
  Free period       : 10 minutes
------------------------------------------------------------------------
  Please keep this ticket until you leave.

...
========================================================================
                            PARKING RECEIPT
========================================================================
  Ticket ID         : TKT-20261205-00001
  Registration No   : MH12AB1234 (CAR)
  Slot              : C01
  Entry time        : 2026-12-05 13:19:49
  Exit time         : 2026-12-05 15:34:49
  Duration          : 2h 15m
  Rate per hour     : Rs. 40.00
------------------------------------------------------------------------
  Parking fee       : Rs. 120.00
  Extra charges     : Rs. 0.00
  AMOUNT PAYABLE    : Rs. 120.00
  Payment           : CASH - PAID
------------------------------------------------------------------------
  Thank you. Drive safely!

...
========================================================================
                       MONTHLY REVENUE - 2026-12
========================================================================
+------------+--------+----------+------------+
| Date       | Method | Payments | Amount     |
+------------+--------+----------+------------+
| 2026-12-05 | CARD   | 1        | Rs. 420.00 |
| 2026-12-05 | CASH   | 1        | Rs. 120.00 |
| 2026-12-05 | UPI    | 1        | Rs. 20.00  |
+------------+--------+----------+------------+
3 record(s).
  TOTAL REVENUE     : Rs. 560.00
```

## Troubleshooting

| Problem | Fix |
|---|---|
| `javac not found` | Install a JDK and add its `bin` folder to `PATH` |
| `SQLite JDBC driver not found` | Run `setup_jdbc.bat` or copy the JAR into `lib\` |
| `Parking full` on a new install | Add slots first (menu 1, option 1) |
| `database is locked` | Close other programs using the database |
| Start with empty data | Close the program and delete `parking_management.db` |

## Testing status

Compiled with JDK 21 using `--release 11`. The 88 automated tests and the console session ran on
**Linux with a minimal test-only JDBC driver** over the system SQLite library, because the Xerial
driver could not be downloaded in the build environment. **The batch files and the Xerial driver have
not been run.** Run `test.bat` on Windows to confirm your setup.
