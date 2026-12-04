-- Run this against your EXISTING database (it does NOT drop any data,
-- unlike lifeline_full_schema.sql which recreates everything from
-- scratch). Safe to run once after pulling the updated app.
--
-- Fixes: "Unknown column 'bli1_0.medical_expense_id'" / billing &
-- admin/revenue pages crashing — those columns didn't exist yet because
-- the live database was created before this update added them.

ALTER TABLE bill_line_items
    ADD COLUMN paid_status ENUM('UNPAID', 'PAID') NOT NULL DEFAULT 'UNPAID',
    ADD COLUMN medical_expense_id BIGINT NULL;

-- Backfill: any line item that belongs to a bill already fully PAID
-- should itself read as PAID, not the new default of UNPAID.
UPDATE bill_line_items bli
JOIN bills b ON b.id = bli.bill_id
SET bli.paid_status = 'PAID'
WHERE b.status = 'PAID';

ALTER TABLE prescriptions
    MODIFY COLUMN status ENUM('PENDING', 'DISPENSED', 'CANCELLED') NOT NULL DEFAULT 'PENDING';

ALTER TABLE lab_test_requests
    MODIFY COLUMN status ENUM('REQUESTED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED') NOT NULL DEFAULT 'REQUESTED';

ALTER TABLE couriers
    MODIFY COLUMN transport_type ENUM('AMBULANCE', 'BIKE', 'MEDEVAC_CHOPPER', 'DRONE', 'COMMERCIAL_FLIGHT') NOT NULL;
