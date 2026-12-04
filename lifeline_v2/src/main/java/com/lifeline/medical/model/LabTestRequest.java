package com.lifeline.medical.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "lab_test_requests")
public class LabTestRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "requested_by_doctor_id", nullable = false)
    private Long requestedByDoctorId;

    @Column(name = "test_type", nullable = false)
    private String testType;

    @Column(name = "test_fee", nullable = false)
    private Double testFee;

    // Stored as plain string; matches ENUM('REQUESTED','IN_PROGRESS','COMPLETED')
    @Column(nullable = false)
    private String status;

    @Column(name = "requested_at")
    private LocalDateTime requestedAt;

    public LabTestRequest() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getPatientId() { return patientId; }
    public void setPatientId(Long patientId) { this.patientId = patientId; }

    public Long getRequestedByDoctorId() { return requestedByDoctorId; }
    public void setRequestedByDoctorId(Long requestedByDoctorId) { this.requestedByDoctorId = requestedByDoctorId; }

    public String getTestType() { return testType; }
    public void setTestType(String testType) { this.testType = testType; }

    public Double getTestFee() { return testFee; }
    public void setTestFee(Double testFee) { this.testFee = testFee; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public LocalDateTime getRequestedAt() { return requestedAt; }
    public void setRequestedAt(LocalDateTime requestedAt) { this.requestedAt = requestedAt; }
}
