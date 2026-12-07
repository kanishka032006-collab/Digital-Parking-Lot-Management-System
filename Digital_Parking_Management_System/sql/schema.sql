-- Schema of parking_management.db (created automatically by DatabaseConnection.java).
-- Money columns are in paise: 4000 = Rs. 40.00
PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS parking_slots (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    slot_code TEXT NOT NULL,
    vehicle_type TEXT NOT NULL CHECK (vehicle_type IN ('CAR','BIKE','VAN')),
    in_service INTEGER NOT NULL DEFAULT 1 CHECK (in_service IN (0,1)),
    active INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0,1)));

CREATE TABLE IF NOT EXISTS vehicles (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    reg_no TEXT NOT NULL UNIQUE,
    vehicle_type TEXT NOT NULL CHECK (vehicle_type IN ('CAR','BIKE','VAN')),
    owner_name TEXT NOT NULL DEFAULT '',
    owner_phone TEXT NOT NULL DEFAULT '',
    registered_at TEXT NOT NULL);

CREATE TABLE IF NOT EXISTS reservations (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    slot_id INTEGER NOT NULL REFERENCES parking_slots(id) ON DELETE RESTRICT,
    vehicle_id INTEGER NOT NULL REFERENCES vehicles(id) ON DELETE RESTRICT,
    start_time TEXT NOT NULL,
    end_time TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'BOOKED' CHECK (status IN ('BOOKED','USED','CANCELLED')), CHECK (end_time > start_time));

CREATE TABLE IF NOT EXISTS parking_records (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    ticket_no TEXT UNIQUE,
    vehicle_id INTEGER NOT NULL REFERENCES vehicles(id) ON DELETE RESTRICT,
    slot_id INTEGER NOT NULL REFERENCES parking_slots(id) ON DELETE RESTRICT,
    reservation_id INTEGER UNIQUE REFERENCES reservations(id) ON DELETE RESTRICT,
    entry_time TEXT NOT NULL, exit_time TEXT,
    hourly_paise INTEGER NOT NULL CHECK (hourly_paise >= 0),
    grace_minutes INTEGER NOT NULL CHECK (grace_minutes >= 0),
    overnight_paise INTEGER NOT NULL CHECK (overnight_paise >= 0),
    lost_ticket_paise INTEGER NOT NULL CHECK (lost_ticket_paise >= 0),
    duration_minutes INTEGER CHECK (duration_minutes >= 0),
    parking_fee_paise INTEGER CHECK (parking_fee_paise >= 0),
    extra_fee_paise INTEGER CHECK (extra_fee_paise >= 0),
    total_paise INTEGER CHECK (total_paise >= 0),
    status TEXT NOT NULL DEFAULT 'PARKED' CHECK (status IN ('PARKED','EXITED')));

CREATE TABLE IF NOT EXISTS payments (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    record_id INTEGER NOT NULL UNIQUE REFERENCES parking_records(id) ON DELETE RESTRICT,
    amount_paise INTEGER NOT NULL CHECK (amount_paise > 0),
    method TEXT NOT NULL CHECK (method IN ('CASH','UPI','CARD')),
    reference_no TEXT UNIQUE,
    paid_at TEXT NOT NULL);

CREATE TABLE IF NOT EXISTS parking_rates (
    vehicle_type TEXT PRIMARY KEY CHECK (vehicle_type IN ('CAR','BIKE','VAN')),
    hourly_paise INTEGER NOT NULL CHECK (hourly_paise >= 0),
    grace_minutes INTEGER NOT NULL CHECK (grace_minutes >= 0),
    overnight_paise INTEGER NOT NULL CHECK (overnight_paise >= 0),
    lost_ticket_paise INTEGER NOT NULL CHECK (lost_ticket_paise >= 0));

CREATE UNIQUE INDEX IF NOT EXISTS ux_parked_vehicle ON parking_records(vehicle_id) WHERE status = 'PARKED';

CREATE UNIQUE INDEX IF NOT EXISTS ux_parked_slot ON parking_records(slot_id) WHERE status = 'PARKED';

CREATE UNIQUE INDEX IF NOT EXISTS ux_slot_code ON parking_slots(slot_code) WHERE active = 1;

CREATE INDEX IF NOT EXISTS ix_reservation_slot ON reservations(slot_id, status);

INSERT OR IGNORE INTO parking_rates VALUES ('CAR', 4000, 10, 10000, 20000);

INSERT OR IGNORE INTO parking_rates VALUES ('BIKE', 2000, 10, 5000, 10000);

INSERT OR IGNORE INTO parking_rates VALUES ('VAN', 6000, 10, 15000, 30000);
