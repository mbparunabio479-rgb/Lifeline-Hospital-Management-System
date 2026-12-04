package com.lifeline.medical.model;

import jakarta.persistence.*;

@Entity
@Table(name = "couriers")
public class Courier {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    // Stored as plain string; matches ENUM('AMBULANCE','MEDEVAC_CHOPPER','DRONE','COMMERCIAL_FLIGHT')
    @Column(name = "transport_type", nullable = false)
    private String transportType;

    // Stored as plain string; matches ENUM('IDLE','ASSIGNED','OFF_DUTY')
    @Column(name = "current_status", nullable = false)
    private String currentStatus;

    @Column(name = "phone_number", nullable = false, length = 20)
    private String phoneNumber;

    public Courier() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public String getTransportType() { return transportType; }
    public void setTransportType(String transportType) { this.transportType = transportType; }

    public String getCurrentStatus() { return currentStatus; }
    public void setCurrentStatus(String currentStatus) { this.currentStatus = currentStatus; }

    public String getPhoneNumber() { return phoneNumber; }
    public void setPhoneNumber(String phoneNumber) { this.phoneNumber = phoneNumber; }
}
