package com.lifeline.medical.model;

import jakarta.persistence.*;

@Entity
@Table(name = "inventory_items")
public class InventoryItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Stored as plain string; matches the DB-side ENUM('ORGAN','BLOOD')
    @Column(nullable = false)
    private String type;

    @Column(name = "specimen_name", nullable = false)
    private String specimenName;

    @Column(name = "blood_type", length = 5, nullable = false)
    private String bloodType;

    @Column(name = "hla_markers")
    private String hlaMarkers;

    // Stored as plain string; matches the DB-side ENUM('AVAILABLE','RESERVED','IN_TRANSIT','CONSUMED')
    @Column(name = "status", nullable = false)
    private String statusBadge;

    @Column(name = "origin_hospital_id", nullable = false)
    private Long originHospitalId;

    @Column(name = "allocated_admission_id")
    private Long allocatedAdmissionId;

    @Column(name = "allocated_recipient_request_id")
    private Long allocatedRecipientRequestId;

    @Column(name = "registered_by_user_id")
    private Long registeredByUserId;

    // Optimistic concurrency control: Hibernate auto-increments this on every
    // UPDATE and rejects the write with an OptimisticLockException if the row
    // was already modified by another transaction since it was read. This is
    // what guarantees an organ/blood unit can never be double-allocated.
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public InventoryItem() {}

    // --- GETTERS AND SETTERS ---
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getSpecimenName() { return specimenName; }
    public void setSpecimenName(String specimenName) { this.specimenName = specimenName; }

    public String getBloodType() { return bloodType; }
    public void setBloodType(String bloodType) { this.bloodType = bloodType; }

    public String getHlaMarkers() { return hlaMarkers; }
    public void setHlaMarkers(String hlaMarkers) { this.hlaMarkers = hlaMarkers; }

    public String getStatusBadge() { return statusBadge; }
    public void setStatusBadge(String statusBadge) { this.statusBadge = statusBadge; }

    public Long getOriginHospitalId() { return originHospitalId; }
    public void setOriginHospitalId(Long originHospitalId) { this.originHospitalId = originHospitalId; }

    public Long getAllocatedAdmissionId() { return allocatedAdmissionId; }
    public void setAllocatedAdmissionId(Long allocatedAdmissionId) { this.allocatedAdmissionId = allocatedAdmissionId; }

    public Long getAllocatedRecipientRequestId() { return allocatedRecipientRequestId; }
    public void setAllocatedRecipientRequestId(Long allocatedRecipientRequestId) { this.allocatedRecipientRequestId = allocatedRecipientRequestId; }

    public Long getRegisteredByUserId() { return registeredByUserId; }
    public void setRegisteredByUserId(Long registeredByUserId) { this.registeredByUserId = registeredByUserId; }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }

    // =========================================================
    // 🔍 ALIAS WRAPPER METHODS (kept for template/controller compatibility)
    // =========================================================

    public String getStatus() { return this.statusBadge; }
    public void setStatus(String status) { this.statusBadge = status; }
}
