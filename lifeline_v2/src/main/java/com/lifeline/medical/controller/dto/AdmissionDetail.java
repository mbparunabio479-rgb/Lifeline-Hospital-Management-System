package com.lifeline.medical.controller.dto;

import com.lifeline.medical.model.Admission;
import com.lifeline.medical.model.MedicalExpense;
import java.util.List;

/**
 * Bundles one Admission with its hospital name and full expense ledger so
 * the patient-history template doesn't need a chain of nested repository
 * calls per row. Also carries the current bed/ward label (if assigned)
 * and, for an active stay with no bed yet, the list of beds available to
 * assign right now — covers the "consulted, then decided to admit" case
 * where a bed wasn't picked at intake time.
 */
public class AdmissionDetail {

    private final Admission admission;
    private final String hospitalName;
    private final List<MedicalExpense> expenses;
    private final double totalExpenses;
    private String bedLabel;
    private String wardName;
    private List<BedOption> availableBedOptions = List.of();

    public AdmissionDetail(Admission admission, String hospitalName, List<MedicalExpense> expenses) {
        this.admission = admission;
        this.hospitalName = hospitalName;
        this.expenses = expenses;
        this.totalExpenses = expenses.stream().mapToDouble(MedicalExpense::getAmount).sum();
    }

    public Admission getAdmission() { return admission; }
    public String getHospitalName() { return hospitalName; }
    public List<MedicalExpense> getExpenses() { return expenses; }
    public double getTotalExpenses() { return totalExpenses; }

    public String getBedLabel() { return bedLabel; }
    public void setBedLabel(String bedLabel) { this.bedLabel = bedLabel; }

    public String getWardName() { return wardName; }
    public void setWardName(String wardName) { this.wardName = wardName; }

    public List<BedOption> getAvailableBedOptions() { return availableBedOptions; }
    public void setAvailableBedOptions(List<BedOption> availableBedOptions) { this.availableBedOptions = availableBedOptions; }

    /** One selectable bed for the "assign a bed now" dropdown. */
    public static class BedOption {
        private final Long id;
        private final String label;

        public BedOption(Long id, String label) {
            this.id = id;
            this.label = label;
        }

        public Long getId() { return id; }
        public String getLabel() { return label; }
    }
}
