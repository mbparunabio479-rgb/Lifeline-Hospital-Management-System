package com.lifeline.medical.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "prescriptions")
public class Prescription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "doctor_id", nullable = false)
    private Long doctorId;

    // Set -> inpatient (dispense immediately, cost auto-logs to this stay).
    // NULL -> outpatient (must be paid via outpatientBillId before dispensing).
    @Column(name = "admission_id")
    private Long admissionId;

    @Column(name = "outpatient_bill_id")
    private Long outpatientBillId;

    // Stored as plain string; matches ENUM('PENDING','DISPENSED')
    @Column(nullable = false)
    private String status;

    @Column(name = "prescribed_at")
    private LocalDateTime prescribedAt;

    public Prescription() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getPatientId() { return patientId; }
    public void setPatientId(Long patientId) { this.patientId = patientId; }

    public Long getDoctorId() { return doctorId; }
    public void setDoctorId(Long doctorId) { this.doctorId = doctorId; }

    public Long getAdmissionId() { return admissionId; }
    public void setAdmissionId(Long admissionId) { this.admissionId = admissionId; }

    public Long getOutpatientBillId() { return outpatientBillId; }
    public void setOutpatientBillId(Long outpatientBillId) { this.outpatientBillId = outpatientBillId; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public LocalDateTime getPrescribedAt() { return prescribedAt; }
    public void setPrescribedAt(LocalDateTime prescribedAt) { this.prescribedAt = prescribedAt; }
}
