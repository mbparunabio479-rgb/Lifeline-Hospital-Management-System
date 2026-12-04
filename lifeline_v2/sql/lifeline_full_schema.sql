-- ====================================================================
-- LIFELINE HOSPITAL MANAGEMENT SYSTEM — FULL SCHEMA (v2)
-- Replaces the earlier transplant-only schema. Run this on a fresh
-- database; it drops everything from the old build first.
-- ====================================================================

CREATE DATABASE IF NOT EXISTS lifeline_dbs;
USE lifeline_dbs;

-- --------------------------------------------------------------------
-- 0. CLEAN SLATE — drop triggers, then tables in dependency order
-- --------------------------------------------------------------------
DROP TRIGGER IF EXISTS trg_inventory_status_audit;
DROP TRIGGER IF EXISTS trg_bed_status_on_admission;
DROP TRIGGER IF EXISTS trg_bed_status_on_discharge;

SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS match_notifications;
DROP TABLE IF EXISTS transit_missions;
DROP TABLE IF EXISTS recipient_requests;
DROP TABLE IF EXISTS inventory_items;
DROP TABLE IF EXISTS audit_ledger;
DROP TABLE IF EXISTS couriers;

DROP TABLE IF EXISTS insurance_claims;
DROP TABLE IF EXISTS insurance_policies;
DROP TABLE IF EXISTS payments;
DROP TABLE IF EXISTS bills;
DROP TABLE IF EXISTS bill_line_items;

DROP TABLE IF EXISTS prescriptions;
DROP TABLE IF EXISTS prescription_items;
DROP TABLE IF EXISTS medicines;

DROP TABLE IF EXISTS lab_reports;
DROP TABLE IF EXISTS lab_test_requests;

DROP TABLE IF EXISTS appointments;
DROP TABLE IF EXISTS doctor_schedules;
DROP TABLE IF EXISTS doctors;

DROP TABLE IF EXISTS medical_expenses;
DROP TABLE IF EXISTS admissions;
DROP TABLE IF EXISTS beds;
DROP TABLE IF EXISTS wards;

DROP TABLE IF EXISTS notifications;
DROP TABLE IF EXISTS patients;
DROP TABLE IF EXISTS users;
DROP TABLE IF EXISTS hospitals;

SET FOREIGN_KEY_CHECKS = 1;

-- ====================================================================
-- 1. CORE: HOSPITALS, USERS, PATIENTS
-- ====================================================================

CREATE TABLE hospitals (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    city VARCHAR(100) NOT NULL,
    latitude DECIMAL(10, 8) NOT NULL,
    longitude DECIMAL(11, 8) NOT NULL
) ENGINE=InnoDB;

-- Module 16: User Management. Role list per the hospital-portal spec,
-- plus DISPATCHER and COURIER carried over from the transplant logistics
-- side of Lifeline (explicitly requested to stay alongside the doc's roles).
CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    role ENUM('ADMIN', 'DOCTOR', 'RECEPTIONIST', 'LAB_TECHNICIAN',
              'PHARMACIST', 'BLOOD_BANK', 'DISPATCHER', 'COURIER', 'BILLING') NOT NULL,
    hospital_id BIGINT NULL,
    full_name VARCHAR(150) NULL,
    phone_number VARCHAR(20) NULL,
    FOREIGN KEY (hospital_id) REFERENCES hospitals(id) ON DELETE SET NULL
) ENGINE=InnoDB;

-- Module 3: Patient Management
CREATE TABLE patients (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    age INT NULL,
    gender ENUM('MALE', 'FEMALE', 'OTHER') NULL,
    phone_number VARCHAR(20) NOT NULL,
    address VARCHAR(255) NULL,
    blood_type VARCHAR(5) NOT NULL,
    hla_markers VARCHAR(100) NULL,
    registered_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- ====================================================================
-- 2. ADMISSION MANAGEMENT (Module 6) — wards, beds, admissions
-- ====================================================================

CREATE TABLE wards (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    hospital_id BIGINT NOT NULL,
    ward_name VARCHAR(100) NOT NULL,
    ward_type ENUM('ICU', 'GENERAL', 'PRIVATE') NOT NULL,
    daily_rate DECIMAL(10, 2) NOT NULL DEFAULT 1000.00,
    FOREIGN KEY (hospital_id) REFERENCES hospitals(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE beds (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    ward_id BIGINT NOT NULL,
    bed_label VARCHAR(20) NOT NULL,
    status ENUM('AVAILABLE', 'OCCUPIED', 'MAINTENANCE') NOT NULL DEFAULT 'AVAILABLE',
    FOREIGN KEY (ward_id) REFERENCES wards(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE admissions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    patient_id BIGINT NOT NULL,
    hospital_id BIGINT NOT NULL,
    bed_id BIGINT NULL,
    doctor_id BIGINT NULL,
    admission_date TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    discharge_date TIMESTAMP NULL,
    diagnosis_notes TEXT NULL,
    FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE RESTRICT,
    FOREIGN KEY (hospital_id) REFERENCES hospitals(id) ON DELETE RESTRICT,
    FOREIGN KEY (bed_id) REFERENCES beds(id) ON DELETE SET NULL
) ENGINE=InnoDB;

-- Every charge a patient accrues — pharmacy dispensing, lab tests, doctor
-- consultations, and (computed at billing time) room/day charges all land
-- here automatically as soon as the originating department acts, rather
-- than requiring anyone to manually "add a charge." paid_status lets the
-- billing counter mark exactly which line items a payment covered without
-- needing a separate join table.
CREATE TABLE medical_expenses (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    admission_id BIGINT NOT NULL,
    charge_description VARCHAR(255) NOT NULL,
    category ENUM('CONSULTATION', 'PHARMACY', 'LAB', 'ROOM', 'OTHER') NOT NULL DEFAULT 'OTHER',
    amount DECIMAL(12, 2) NOT NULL,
    paid_status ENUM('UNPAID', 'PAID') NOT NULL DEFAULT 'UNPAID',
    bill_id BIGINT NULL,
    logged_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (admission_id) REFERENCES admissions(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ====================================================================
-- 3. DOCTOR MANAGEMENT (Module 4) & APPOINTMENTS (Module 5)
-- ====================================================================

CREATE TABLE doctors (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    hospital_id BIGINT NOT NULL,
    specialization VARCHAR(100) NOT NULL,
    experience_years INT NOT NULL DEFAULT 0,
    consultation_fee DECIMAL(10, 2) NOT NULL DEFAULT 500.00,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (hospital_id) REFERENCES hospitals(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE doctor_schedules (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    doctor_id BIGINT NOT NULL,
    day_of_week ENUM('MONDAY','TUESDAY','WEDNESDAY','THURSDAY','FRIDAY','SATURDAY','SUNDAY') NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    FOREIGN KEY (doctor_id) REFERENCES doctors(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE appointments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    patient_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    appointment_date DATE NOT NULL,
    appointment_time TIME NOT NULL,
    status ENUM('UPCOMING', 'COMPLETED', 'CANCELLED') NOT NULL DEFAULT 'UPCOMING',
    notes TEXT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    FOREIGN KEY (doctor_id) REFERENCES doctors(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ====================================================================
-- 6. LABORATORY MODULE (Module 11)
-- ====================================================================

CREATE TABLE lab_test_requests (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    patient_id BIGINT NOT NULL,
    requested_by_doctor_id BIGINT NOT NULL,
    test_type VARCHAR(100) NOT NULL,
    test_fee DECIMAL(10, 2) NOT NULL DEFAULT 500.00,
    status ENUM('REQUESTED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED') NOT NULL DEFAULT 'REQUESTED',
    requested_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    FOREIGN KEY (requested_by_doctor_id) REFERENCES doctors(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE lab_reports (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    test_request_id BIGINT NOT NULL UNIQUE,
    result_summary TEXT NOT NULL,
    uploaded_by_user_id BIGINT NULL,
    uploaded_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (test_request_id) REFERENCES lab_test_requests(id) ON DELETE CASCADE,
    FOREIGN KEY (uploaded_by_user_id) REFERENCES users(id) ON DELETE SET NULL
) ENGINE=InnoDB;

-- ====================================================================
-- 7. PHARMACY MODULE (Module 12)
-- ====================================================================

CREATE TABLE medicines (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    hospital_id BIGINT NOT NULL,
    medicine_name VARCHAR(150) NOT NULL,
    stock_units INT NOT NULL DEFAULT 0,
    unit_price DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    FOREIGN KEY (hospital_id) REFERENCES hospitals(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- admission_id is the inpatient/outpatient switch for the whole pharmacy
-- gating model: set -> patient is currently admitted, so the pharmacist
-- dispenses immediately and the cost auto-logs as a medical_expense against
-- that stay (real-hospital norm — you don't withhold an inpatient's
-- medication over an unsettled bill). NULL -> walk-in/outpatient request,
-- which needs a standalone bill generated and marked PAID at the billing
-- counter before PharmacyController will allow dispensing at all.
CREATE TABLE prescriptions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    patient_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    admission_id BIGINT NULL,
    outpatient_bill_id BIGINT NULL,
    status ENUM('PENDING', 'DISPENSED', 'CANCELLED') NOT NULL DEFAULT 'PENDING',
    prescribed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    FOREIGN KEY (doctor_id) REFERENCES doctors(id) ON DELETE CASCADE,
    FOREIGN KEY (admission_id) REFERENCES admissions(id) ON DELETE SET NULL
) ENGINE=InnoDB;

CREATE TABLE prescription_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    prescription_id BIGINT NOT NULL,
    medicine_id BIGINT NOT NULL,
    quantity INT NOT NULL,
    dosage_instructions VARCHAR(255) NULL,
    FOREIGN KEY (prescription_id) REFERENCES prescriptions(id) ON DELETE CASCADE,
    FOREIGN KEY (medicine_id) REFERENCES medicines(id) ON DELETE RESTRICT
) ENGINE=InnoDB;

-- ====================================================================
-- 8. BILLING & INSURANCE (Modules 13, 14)
-- ====================================================================

CREATE TABLE bills (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    admission_id BIGINT NULL,
    patient_id BIGINT NOT NULL,
    total_amount DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    status ENUM('UNPAID', 'PARTIALLY_PAID', 'PAID') NOT NULL DEFAULT 'UNPAID',
    generated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (admission_id) REFERENCES admissions(id) ON DELETE SET NULL,
    FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE bill_line_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    bill_id BIGINT NOT NULL,
    description VARCHAR(255) NOT NULL,
    category ENUM('CONSULTATION', 'LAB', 'ROOM', 'PHARMACY', 'MEDICINE', 'OTHER') NOT NULL DEFAULT 'OTHER',
    amount DECIMAL(12, 2) NOT NULL,
    paid_status ENUM('UNPAID', 'PAID') NOT NULL DEFAULT 'UNPAID',
    medical_expense_id BIGINT NULL,
    FOREIGN KEY (bill_id) REFERENCES bills(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- medical_expenses.bill_id can only reference bills once this table exists,
-- so the FK is wired here rather than on the medical_expenses CREATE TABLE
-- above (same forward-reference pattern used for inventory_items <->
-- recipient_requests earlier in this file).
ALTER TABLE medical_expenses
    ADD CONSTRAINT fk_medical_expense_bill
    FOREIGN KEY (bill_id) REFERENCES bills(id) ON DELETE SET NULL;

ALTER TABLE prescriptions
    ADD CONSTRAINT fk_prescription_outpatient_bill
    FOREIGN KEY (outpatient_bill_id) REFERENCES bills(id) ON DELETE SET NULL;

CREATE TABLE payments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    bill_id BIGINT NOT NULL,
    amount_paid DECIMAL(12, 2) NOT NULL,
    payment_method ENUM('CASH', 'CARD', 'UPI', 'INSURANCE') NOT NULL,
    paid_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (bill_id) REFERENCES bills(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE insurance_policies (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    patient_id BIGINT NOT NULL,
    policy_number VARCHAR(100) NOT NULL UNIQUE,
    provider_name VARCHAR(150) NOT NULL,
    coverage_amount DECIMAL(12, 2) NOT NULL,
    FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE insurance_claims (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    policy_id BIGINT NOT NULL,
    bill_id BIGINT NOT NULL,
    claim_amount DECIMAL(12, 2) NOT NULL,
    status ENUM('SUBMITTED', 'APPROVED', 'REJECTED') NOT NULL DEFAULT 'SUBMITTED',
    submitted_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (policy_id) REFERENCES insurance_policies(id) ON DELETE CASCADE,
    FOREIGN KEY (bill_id) REFERENCES bills(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ====================================================================
-- 9. BLOOD BANK MODULE (Module 8) + ORGAN DONATION (Module 9)
-- This is Lifeline's original transplant engine, kept intact and
-- re-skinned as the doc's Blood Bank + Organ Donation modules. Couriers
-- and dispatch (your explicit ask) live alongside it rather than being
-- folded away, since "tracking" in the doc maps directly onto transit
-- missions you already built.
-- ====================================================================

CREATE TABLE inventory_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    type ENUM('ORGAN', 'BLOOD') NOT NULL,
    specimen_name VARCHAR(100) NOT NULL,
    blood_type VARCHAR(5) NOT NULL,
    hla_markers VARCHAR(100) NULL,
    status ENUM('AVAILABLE', 'RESERVED', 'IN_TRANSIT', 'CONSUMED') NOT NULL DEFAULT 'AVAILABLE',
    origin_hospital_id BIGINT NOT NULL,
    allocated_admission_id BIGINT NULL,
    allocated_recipient_request_id BIGINT NULL,
    registered_by_user_id BIGINT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    FOREIGN KEY (origin_hospital_id) REFERENCES hospitals(id) ON DELETE RESTRICT,
    FOREIGN KEY (allocated_admission_id) REFERENCES admissions(id) ON DELETE SET NULL,
    FOREIGN KEY (registered_by_user_id) REFERENCES users(id) ON DELETE SET NULL
) ENGINE=InnoDB;

CREATE TABLE recipient_requests (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    patient_id BIGINT NOT NULL,
    hospital_id BIGINT NOT NULL,
    needed_type ENUM('ORGAN', 'BLOOD') NOT NULL,
    needed_specimen_name VARCHAR(100) NOT NULL,
    urgency_score INT NOT NULL,
    status ENUM('WAITING', 'FULFILLED', 'CANCELLED') NOT NULL DEFAULT 'WAITING',
    registered_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    fulfilled_by_item_id BIGINT NULL,
    FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    FOREIGN KEY (hospital_id) REFERENCES hospitals(id) ON DELETE RESTRICT,
    FOREIGN KEY (fulfilled_by_item_id) REFERENCES inventory_items(id) ON DELETE SET NULL
) ENGINE=InnoDB;

ALTER TABLE inventory_items
    ADD CONSTRAINT fk_inventory_allocated_request
    FOREIGN KEY (allocated_recipient_request_id) REFERENCES recipient_requests(id) ON DELETE SET NULL;

CREATE TABLE match_notifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    item_id BIGINT NOT NULL,
    admission_id BIGINT NULL,
    recipient_request_id BIGINT NULL,
    hospital_id BIGINT NOT NULL,
    priority_score DECIMAL(5, 2) NOT NULL,
    status ENUM('PENDING', 'CLAIMED', 'CLOSED') NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (item_id) REFERENCES inventory_items(id) ON DELETE CASCADE,
    FOREIGN KEY (admission_id) REFERENCES admissions(id) ON DELETE CASCADE,
    FOREIGN KEY (recipient_request_id) REFERENCES recipient_requests(id) ON DELETE CASCADE,
    FOREIGN KEY (hospital_id) REFERENCES hospitals(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE audit_ledger (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    item_id BIGINT NOT NULL,
    action_performed VARCHAR(50) NOT NULL,
    previous_status VARCHAR(20) NULL,
    new_status VARCHAR(20) NOT NULL,
    changed_by_user VARCHAR(100) NOT NULL,
    timestamp TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    payload_hash CHAR(64) NOT NULL
) ENGINE=InnoDB;

CREATE TABLE couriers (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    transport_type ENUM('AMBULANCE', 'BIKE', 'MEDEVAC_CHOPPER', 'DRONE', 'COMMERCIAL_FLIGHT') NOT NULL,
    current_status ENUM('IDLE', 'ASSIGNED', 'OFF_DUTY') NOT NULL DEFAULT 'IDLE',
    phone_number VARCHAR(20) NOT NULL,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE transit_missions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    item_id BIGINT NOT NULL UNIQUE,
    courier_id BIGINT NOT NULL,
    start_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    mission_status ENUM('PREPARING', 'EN_ROUTE', 'DELIVERED', 'COMPROMISED') NOT NULL DEFAULT 'PREPARING',
    FOREIGN KEY (item_id) REFERENCES inventory_items(id) ON DELETE RESTRICT,
    FOREIGN KEY (courier_id) REFERENCES couriers(id) ON DELETE RESTRICT
) ENGINE=InnoDB;

-- ====================================================================
-- 10. NOTIFICATIONS (cross-module, used by Dashboard/Reports later)
-- ====================================================================

CREATE TABLE notifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NULL,
    hospital_id BIGINT NULL,
    message VARCHAR(500) NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (hospital_id) REFERENCES hospitals(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ====================================================================
-- 11. TRIGGERS
-- ====================================================================

DELIMITER $$
CREATE TRIGGER trg_inventory_status_audit
AFTER UPDATE ON inventory_items
FOR EACH ROW
BEGIN
    IF OLD.status <> NEW.status THEN
        INSERT INTO audit_ledger (item_id, action_performed, previous_status, new_status, changed_by_user, payload_hash)
        VALUES (NEW.id, 'STATUS_CHANGE', OLD.status, NEW.status, USER(), SHA2(CONCAT(NEW.id, OLD.status, NEW.status, NOW()), 256));
    END IF;
END$$
DELIMITER ;

-- A bed flips OCCUPIED the instant an admission claims it, and back to
-- AVAILABLE the instant that admission's discharge_date is set — keeps
-- the Bed Management view (Module 6) accurate without the app needing to
-- remember to update both tables in lockstep.
DELIMITER $$
CREATE TRIGGER trg_bed_status_on_admission
AFTER INSERT ON admissions
FOR EACH ROW
BEGIN
    IF NEW.bed_id IS NOT NULL THEN
        UPDATE beds SET status = 'OCCUPIED' WHERE id = NEW.bed_id;
    END IF;
END$$
DELIMITER ;

DELIMITER $$
CREATE TRIGGER trg_bed_status_on_discharge
AFTER UPDATE ON admissions
FOR EACH ROW
BEGIN
    IF NEW.discharge_date IS NOT NULL AND OLD.discharge_date IS NULL AND NEW.bed_id IS NOT NULL THEN
        UPDATE beds SET status = 'AVAILABLE' WHERE id = NEW.bed_id;
    END IF;
END$$
DELIMITER ;

-- ====================================================================
-- 12. SEED DATA
-- ====================================================================

INSERT INTO hospitals (name, city, latitude, longitude) VALUES
('Apollo Hospitals', 'Chennai', 13.061200, 80.252900),
('AIIMS', 'New Delhi', 28.567200, 77.210000);

-- Wards & beds for both hospitals
INSERT INTO wards (hospital_id, ward_name, ward_type) VALUES
(1, 'ICU Wing A', 'ICU'),
(1, 'General Ward 1', 'GENERAL'),
(1, 'Private Suite 1', 'PRIVATE'),
(2, 'ICU Wing B', 'ICU'),
(2, 'General Ward 2', 'GENERAL');

INSERT INTO beds (ward_id, bed_label, status) VALUES
(1, 'ICU-A-01', 'AVAILABLE'), (1, 'ICU-A-02', 'AVAILABLE'),
(2, 'GEN-1-01', 'AVAILABLE'), (2, 'GEN-1-02', 'AVAILABLE'), (2, 'GEN-1-03', 'AVAILABLE'),
(3, 'PVT-1-01', 'AVAILABLE'),
(4, 'ICU-B-01', 'AVAILABLE'),
(5, 'GEN-2-01', 'AVAILABLE'), (5, 'GEN-2-02', 'AVAILABLE');

-- Users — one per new role, plus dispatcher/courier retained
INSERT INTO users (username, password_hash, email, role, hospital_id, full_name, phone_number) VALUES
('admin',            'admin123',     'admin@lifeline.med',       'ADMIN',          NULL, 'System Administrator', '+910000000000'),
('dr_arjun',         'doctor123',    'arjun@lifeline.med',       'DOCTOR',         1,    'Dr. Arjun Mehta',      '+919900000001'),
('dr_kavya',         'doctor123',    'kavya.doc@lifeline.med',   'DOCTOR',         2,    'Dr. Kavya Iyer',       '+919900000002'),
('reception_neha',   'reception123', 'neha.r@lifeline.med',      'RECEPTIONIST',   1,    'Neha Sharma',          '+919900000004'),
('labtech_ravi',     'labtech123',   'ravi.lab@lifeline.med',    'LAB_TECHNICIAN', 1,    'Ravi Kumar',           '+919900000005'),
('pharmacist_devi',  'pharma123',    'devi.pharm@lifeline.med',  'PHARMACIST',     1,    'Devi Lakshmi',         '+919900000006'),
('bloodbank_arun',   'blood123',     'arun.bb@lifeline.med',     'BLOOD_BANK',     1,    'Arun Bloodbank Officer','+919900000007'),
('dispatcher_kavya', 'dispatch123',  'kavya@lifeline.med',       'DISPATCHER',     NULL, 'Kavya Dispatch',       '+919900000008'),
('courier_meera',    'hashed_pass_456', 'meera@lifeline.org',    'COURIER',        NULL, 'Meera Courier',        '+919999977777'),
('courier_dan',      'hashed_pass_123', 'dan@lifeline.org',      'COURIER',        NULL, 'Dan Courier',          '+919999988888'),
('billing_kavitha',  'billing123',   'kavitha.bill@lifeline.med','BILLING',        1,    'Kavitha Counter',      '+919900000009');

-- Doctors (linked to the doctor user accounts above)
INSERT INTO doctors (user_id, hospital_id, specialization, experience_years, consultation_fee) VALUES
((SELECT id FROM users WHERE username = 'dr_arjun'), 1, 'Cardiology', 12, 800.00),
((SELECT id FROM users WHERE username = 'dr_kavya'), 2, 'Nephrology', 9, 700.00);

INSERT INTO doctor_schedules (doctor_id, day_of_week, start_time, end_time) VALUES
(1, 'MONDAY', '09:00:00', '17:00:00'),
(1, 'WEDNESDAY', '09:00:00', '17:00:00'),
(1, 'FRIDAY', '09:00:00', '13:00:00'),
(2, 'TUESDAY', '10:00:00', '18:00:00'),
(2, 'THURSDAY', '10:00:00', '18:00:00');

-- Couriers
INSERT INTO couriers (user_id, transport_type, current_status, phone_number) VALUES
((SELECT id FROM users WHERE username = 'courier_dan'), 'MEDEVAC_CHOPPER', 'ASSIGNED', '+919999988888'),
((SELECT id FROM users WHERE username = 'courier_meera'), 'AMBULANCE', 'IDLE', '+919999977777');

-- Patients
INSERT INTO patients (name, age, gender, phone_number, address, blood_type, hla_markers) VALUES
('Priya Nair', 52, 'FEMALE', '+919876543210', 'Chennai, TN', 'O-', 'HLA-A24'),
('Rohan Mehta', 47, 'MALE', '+919812345678', 'New Delhi, DL', 'B+', 'HLA-B07');

-- Admissions (with bed assignment)
INSERT INTO admissions (patient_id, hospital_id, bed_id, doctor_id, admission_date, discharge_date, diagnosis_notes) VALUES
(1, 1, NULL, 1, '2026-05-01 10:00:00', '2026-05-10 14:00:00', 'Initial dynamic cardiac evaluation - stable.'),
(1, 1, 1, 1, '2026-06-08 08:00:00', NULL, 'Critical heart failure state. Immediate transplantation required.'),
(2, 2, 7, 2, '2026-03-12 09:00:00', '2026-03-15 11:00:00', 'Routine dialysis cycle - no complications.'),
(2, 2, 7, 2, '2026-04-20 14:00:00', '2026-04-22 09:30:00', 'Recurrent fluid retention, monitored and stabilized.'),
(2, 2, 7, 2, '2026-06-15 07:00:00', NULL, 'Kidney function declining - evaluating for transplant waitlist.');

INSERT INTO medical_expenses (admission_id, charge_description, category, amount, paid_status) VALUES
(1, 'Diagnostic Eco-Cardiogram', 'LAB', 5000.00, 'PAID'),
(1, 'General Ward Room Charges', 'ROOM', 10000.00, 'PAID'),
(2, 'ICU Ventilator Support Allocation', 'ROOM', 25000.00, 'UNPAID'),
(2, 'Emergency Surgical Team Setup', 'OTHER', 50000.00, 'UNPAID'),
(3, 'Dialysis Session Package', 'OTHER', 8000.00, 'UNPAID'),
(4, 'Dialysis Session Package', 'OTHER', 8000.00, 'UNPAID'),
(4, 'Diuretic Therapy Course', 'PHARMACY', 3000.00, 'UNPAID'),
(5, 'Renal Function Panel', 'LAB', 4500.00, 'UNPAID'),
(5, 'Nephrology Consultation', 'CONSULTATION', 2000.00, 'UNPAID');

-- Appointments
INSERT INTO appointments (patient_id, doctor_id, appointment_date, appointment_time, status, notes) VALUES
(1, 1, '2026-06-25', '10:30:00', 'UPCOMING', 'Post-transplant follow-up'),
(2, 2, '2026-06-22', '11:00:00', 'UPCOMING', 'Kidney function review');

-- Lab
INSERT INTO lab_test_requests (patient_id, requested_by_doctor_id, test_type, test_fee, status) VALUES
(1, 1, 'Blood Test - Complete Panel', 600.00, 'COMPLETED'),
(2, 2, 'Renal Function Panel', 750.00, 'IN_PROGRESS');

INSERT INTO lab_reports (test_request_id, result_summary, uploaded_by_user_id) VALUES
(1, 'Hemoglobin 13.2 g/dL, WBC normal range, platelets normal. No acute abnormalities.',
   (SELECT id FROM users WHERE username = 'labtech_ravi'));

-- Pharmacy
INSERT INTO medicines (hospital_id, medicine_name, stock_units, unit_price) VALUES
(1, 'Paracetamol 500mg', 500, 2.50),
(1, 'Insulin Glargine', 80, 350.00),
(1, 'Amoxicillin 250mg', 200, 8.00),
(2, 'Paracetamol 500mg', 300, 2.50);

-- Priya's prescription is tied to her active admission (#2) — inpatient,
-- so the pharmacist can dispense it immediately and the cost auto-logs.
INSERT INTO prescriptions (patient_id, doctor_id, admission_id, status) VALUES
(1, 1, 2, 'PENDING');

INSERT INTO prescription_items (prescription_id, medicine_id, quantity, dosage_instructions) VALUES
(1, 1, 10, 'Twice daily after food');

-- Billing
INSERT INTO bills (admission_id, patient_id, total_amount, status) VALUES
(1, 1, 15000.00, 'PAID'),
(2, 1, 75000.00, 'UNPAID');

INSERT INTO bill_line_items (bill_id, description, category, amount) VALUES
(1, 'Diagnostic Eco-Cardiogram', 'LAB', 5000.00),
(1, 'General Ward Room Charges', 'ROOM', 10000.00),
(2, 'ICU Ventilator Support Allocation', 'ROOM', 25000.00),
(2, 'Emergency Surgical Team Setup', 'OTHER', 50000.00);

INSERT INTO payments (bill_id, amount_paid, payment_method) VALUES
(1, 15000.00, 'CARD');

-- Insurance
INSERT INTO insurance_policies (patient_id, policy_number, provider_name, coverage_amount) VALUES
(1, 'POL-2026-001', 'Star Health', 500000.00);

INSERT INTO insurance_claims (policy_id, bill_id, claim_amount, status) VALUES
(1, 2, 75000.00, 'SUBMITTED');

-- Blood Bank / Organ Donation inventory
INSERT INTO inventory_items (type, specimen_name, blood_type, hla_markers, status, origin_hospital_id, allocated_admission_id) VALUES
('ORGAN', 'Heart', 'O-', 'HLA-A24', 'IN_TRANSIT', 2, 2),
('BLOOD', 'O-Negative Plasma Pack', 'O-', NULL, 'AVAILABLE', 1, NULL);

INSERT INTO transit_missions (item_id, courier_id, mission_status) VALUES
(1, 1, 'EN_ROUTE');

INSERT INTO match_notifications (item_id, admission_id, hospital_id, priority_score, status) VALUES
(2, 2, 1, 87.50, 'PENDING');

INSERT INTO recipient_requests (patient_id, hospital_id, needed_type, needed_specimen_name, urgency_score, status) VALUES
(2, 2, 'ORGAN', 'Kidney', 70, 'WAITING');

-- Notifications
INSERT INTO notifications (user_id, hospital_id, message, is_read) VALUES
((SELECT id FROM users WHERE username = 'bloodbank_arun'), 1, 'New O-Negative Plasma Pack registered as AVAILABLE.', FALSE);
