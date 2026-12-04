package com.lifeline.medical.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * A standing record of "this patient needs this kind of specimen",
 * independent of whether they currently have an active hospital
 * admission. This is the actual transplant/blood waitlist — a patient
 * gets registered for a need once, and stays matchable against every
 * future specimen registration until fulfilled or cancelled, rather than
 * only being considered during whatever window they happen to be admitted.
 */
@Entity
@Table(name = "recipient_requests")
public class RecipientRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "hospital_id", nullable = false)
    private Long hospitalId;

    // Stored as plain string; matches the DB-side ENUM('ORGAN','BLOOD')
    @Column(name = "needed_type", nullable = false)
    private String neededType;

    @Column(name = "needed_specimen_name", nullable = false)
    private String neededSpecimenName;

    @Column(name = "urgency_score", nullable = false)
    private Integer urgencyScore;

    // Stored as plain string; matches the DB-side ENUM('WAITING','FULFILLED','CANCELLED')
    @Column(nullable = false)
    private String status;

    @Column(name = "registered_at")
    private LocalDateTime registeredAt;

    @Column(name = "fulfilled_by_item_id")
    private Long fulfilledByItemId;

    public RecipientRequest() {}

    public RecipientRequest(Long patientId, Long hospitalId, String neededType, String neededSpecimenName,
                             Integer urgencyScore, String status) {
        this.patientId = patientId;
        this.hospitalId = hospitalId;
        this.neededType = neededType;
        this.neededSpecimenName = neededSpecimenName;
        this.urgencyScore = urgencyScore;
        this.status = status;
        this.registeredAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getPatientId() { return patientId; }
    public void setPatientId(Long patientId) { this.patientId = patientId; }

    public Long getHospitalId() { return hospitalId; }
    public void setHospitalId(Long hospitalId) { this.hospitalId = hospitalId; }

    public String getNeededType() { return neededType; }
    public void setNeededType(String neededType) { this.neededType = neededType; }

    public String getNeededSpecimenName() { return neededSpecimenName; }
    public void setNeededSpecimenName(String neededSpecimenName) { this.neededSpecimenName = neededSpecimenName; }

    public Integer getUrgencyScore() { return urgencyScore; }
    public void setUrgencyScore(Integer urgencyScore) { this.urgencyScore = urgencyScore; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public LocalDateTime getRegisteredAt() { return registeredAt; }
    public void setRegisteredAt(LocalDateTime registeredAt) { this.registeredAt = registeredAt; }

    public Long getFulfilledByItemId() { return fulfilledByItemId; }
    public void setFulfilledByItemId(Long fulfilledByItemId) { this.fulfilledByItemId = fulfilledByItemId; }
}
