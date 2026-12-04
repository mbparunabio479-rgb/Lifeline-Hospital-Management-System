package com.lifeline.medical.model;

import jakarta.persistence.*;

@Entity
@Table(name = "bill_line_items")
public class BillLineItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "bill_id", nullable = false)
    private Long billId;

    @Column(nullable = false)
    private String description;

    // Stored as plain string; matches ENUM('CONSULTATION','LAB','ROOM','MEDICINE','OTHER')
    @Column(nullable = false)
    private String category;

    @Column(nullable = false)
    private Double amount;

    // Stored as plain string; matches ENUM('UNPAID','PAID')
    @Column(name = "paid_status", nullable = false)
    private String paidStatus = "UNPAID";

    // Links back to the medical_expenses row this line item was billed
    // from, so paying this one line item can flip that expense to PAID
    // too. Null for computed-on-the-fly lines like the ROOM charge, which
    // have no underlying medical_expense row.
    @Column(name = "medical_expense_id")
    private Long medicalExpenseId;

    public BillLineItem() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getBillId() { return billId; }
    public void setBillId(Long billId) { this.billId = billId; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public Double getAmount() { return amount; }
    public void setAmount(Double amount) { this.amount = amount; }

    public String getPaidStatus() { return paidStatus; }
    public void setPaidStatus(String paidStatus) { this.paidStatus = paidStatus; }

    public Long getMedicalExpenseId() { return medicalExpenseId; }
    public void setMedicalExpenseId(Long medicalExpenseId) { this.medicalExpenseId = medicalExpenseId; }
}
