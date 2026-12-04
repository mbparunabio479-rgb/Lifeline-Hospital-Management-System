package com.lifeline.medical.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "medical_expenses")
public class MedicalExpense {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "admission_id", nullable = false)
    private Long admissionId;

    @Column(name = "charge_description", nullable = false)
    private String chargeDescription;

    // Stored as plain string; matches ENUM('CONSULTATION','PHARMACY','LAB','ROOM','OTHER')
    @Column(nullable = false)
    private String category;

    @Column(name = "amount", nullable = false)
    private Double amount;

    // Stored as plain string; matches ENUM('UNPAID','PAID')
    @Column(name = "paid_status", nullable = false)
    private String paidStatus;

    @Column(name = "bill_id")
    private Long billId;

    @Column(name = "logged_at")
    private LocalDateTime loggedAt;

    public MedicalExpense() {}

    public MedicalExpense(Long admissionId, String chargeDescription, String category, Double amount) {
        this.admissionId = admissionId;
        this.chargeDescription = chargeDescription;
        this.category = category;
        this.amount = amount;
        this.paidStatus = "UNPAID";
        this.loggedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getAdmissionId() { return admissionId; }
    public void setAdmissionId(Long admissionId) { this.admissionId = admissionId; }

    public String getChargeDescription() { return chargeDescription; }
    public void setChargeDescription(String chargeDescription) { this.chargeDescription = chargeDescription; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public Double getAmount() { return amount; }
    public void setAmount(Double amount) { this.amount = amount; }

    public String getPaidStatus() { return paidStatus; }
    public void setPaidStatus(String paidStatus) { this.paidStatus = paidStatus; }

    public Long getBillId() { return billId; }
    public void setBillId(Long billId) { this.billId = billId; }

    public LocalDateTime getLoggedAt() { return loggedAt; }
    public void setLoggedAt(LocalDateTime loggedAt) { this.loggedAt = loggedAt; }
}
