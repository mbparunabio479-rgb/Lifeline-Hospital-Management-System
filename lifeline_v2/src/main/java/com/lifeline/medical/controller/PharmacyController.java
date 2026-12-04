package com.lifeline.medical.controller;

import com.lifeline.medical.model.*;
import com.lifeline.medical.repository.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Module 12: Pharmacy. A pharmacist sees their hospital's medicine
 * inventory and every still-PENDING prescription network-wide, and
 * dispenses by deducting stock + flipping the prescription to DISPENSED.
 *
 * Dispensing now also auto-logs the cost as a real charge — this is the
 * fix for the bug where a patient's medicine cost vanished into nothing
 * after being dispensed:
 *  - INPATIENT (prescription.admissionId set): dispense immediately, the
 *    cost lands as a PHARMACY-category medical_expense against that stay.
 *    Real hospitals don't withhold an admitted patient's medication over
 *    an unpaid bill, so there's no payment gate here.
 *  - OUTPATIENT (prescription.admissionId null): dispensing is BLOCKED
 *    until a standalone bill has been generated and marked PAID at the
 *    billing counter. The dispense button itself reflects this state.
 */
@Controller
@RequestMapping("/pharmacy")
public class PharmacyController {

    private final MedicineRepository medicineRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final PrescriptionItemRepository prescriptionItemRepository;
    private final PatientRepository patientRepository;
    private final UserRepository userRepository;
    private final MedicalExpenseRepository medicalExpenseRepository;
    private final BillRepository billRepository;

    public PharmacyController(MedicineRepository medicineRepository,
                               PrescriptionRepository prescriptionRepository,
                               PrescriptionItemRepository prescriptionItemRepository,
                               PatientRepository patientRepository,
                               UserRepository userRepository,
                               MedicalExpenseRepository medicalExpenseRepository,
                               BillRepository billRepository) {
        this.medicineRepository = medicineRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.prescriptionItemRepository = prescriptionItemRepository;
        this.patientRepository = patientRepository;
        this.userRepository = userRepository;
        this.medicalExpenseRepository = medicalExpenseRepository;
        this.billRepository = billRepository;
    }

    @GetMapping
    public String showPharmacyDashboard(Model model, Authentication authentication) {
        Long hospitalId = userRepository.findByUsername(authentication.getName())
            .map(User::getHospitalId).orElse(null);

        model.addAttribute("medicines", hospitalId != null ? medicineRepository.findByHospitalId(hospitalId) : List.of());
        model.addAttribute("blankMedicine", new Medicine());

        List<Prescription> pending = prescriptionRepository.findByStatus("PENDING");
        List<Map<String, Object>> enriched = pending.stream().map(p -> {
            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("prescription", p);
            row.put("patientName", null);
            patientRepository.findById(p.getPatientId()).ifPresent(pt -> row.put("patientName", pt.getName()));
            row.put("items", prescriptionItemRepository.findByPrescriptionId(p.getId()).stream().map(item -> {
                Map<String, Object> itemRow = new java.util.LinkedHashMap<>();
                itemRow.put("item", item);
                Medicine medicine = medicineRepository.findById(item.getMedicineId()).orElse(null);
                itemRow.put("medicineName", medicine != null ? medicine.getMedicineName() : "Unknown medicine");
                itemRow.put("unitPrice", medicine != null ? medicine.getUnitPrice() : 0.0);
                itemRow.put("lineCost", medicine != null ? medicine.getUnitPrice() * item.getQuantity() : 0.0);
                return itemRow;
            }).toList());

            // Inpatient -> always dispensable. Outpatient -> only dispensable
            // once their standalone bill exists and is marked PAID.
            boolean isInpatient = p.getAdmissionId() != null;
            boolean canDispense = isInpatient;
            String gateMessage = null;
            if (!isInpatient) {
                if (p.getOutpatientBillId() == null) {
                    gateMessage = "Outpatient — no bill generated yet. Send to Billing Counter first.";
                } else {
                    Bill bill = billRepository.findById(p.getOutpatientBillId()).orElse(null);
                    if (bill != null && "PAID".equals(bill.getStatus())) {
                        canDispense = true;
                    } else {
                        gateMessage = "Outpatient bill #" + p.getOutpatientBillId() + " is unpaid — cannot dispense until settled.";
                    }
                }
            }
            row.put("isInpatient", isInpatient);
            row.put("canDispense", canDispense);
            row.put("gateMessage", gateMessage);

            return row;
        }).toList();
        model.addAttribute("pendingPrescriptions", enriched);

        return "pharmacy-dashboard";
    }

    @PostMapping("/medicine/add")
    public String addMedicine(@ModelAttribute Medicine medicine, Authentication authentication) {
        Long hospitalId = userRepository.findByUsername(authentication.getName())
            .map(User::getHospitalId).orElse(null);
        medicine.setHospitalId(hospitalId);
        medicineRepository.save(medicine);
        return "redirect:/pharmacy";
    }

    @PostMapping("/medicine/{id}/restock")
    public String restockMedicine(@PathVariable("id") Long medicineId,
                                   @RequestParam("addUnits") Integer addUnits) {
        medicineRepository.findById(medicineId).ifPresent(m -> {
            m.setStockUnits(m.getStockUnits() + addUnits);
            medicineRepository.save(m);
        });
        return "redirect:/pharmacy";
    }

    /**
     * Lets the pharmacist trim a quantity down (e.g. patient can only
     * afford 5 of the 10 tablets prescribed) before dispensing. Only
     * allowed while the prescription is still PENDING — once dispensed,
     * stock has already been deducted and a charge already logged, so
     * editing after the fact would desync both.
     */
    @PostMapping("/prescription/item/{itemId}/update-quantity")
    public String updateItemQuantity(@PathVariable("itemId") Long itemId,
                                      @RequestParam("quantity") Integer quantity) {
        prescriptionItemRepository.findById(itemId).ifPresent(item -> {
            Prescription prescription = prescriptionRepository.findById(item.getPrescriptionId()).orElse(null);
            if (prescription == null || !"PENDING".equals(prescription.getStatus())) return;

            if (quantity <= 0) {
                removeItemAndCancelIfEmpty(item);
            } else {
                item.setQuantity(quantity);
                prescriptionItemRepository.save(item);
            }
        });
        return "redirect:/pharmacy";
    }

    /** Drops a medicine the patient doesn't want, entirely, before dispensing. */
    @PostMapping("/prescription/item/{itemId}/delete")
    public String deleteItem(@PathVariable("itemId") Long itemId) {
        prescriptionItemRepository.findById(itemId).ifPresent(item -> {
            Prescription prescription = prescriptionRepository.findById(item.getPrescriptionId()).orElse(null);
            if (prescription == null || !"PENDING".equals(prescription.getStatus())) return;
            removeItemAndCancelIfEmpty(item);
        });
        return "redirect:/pharmacy";
    }

    /** Deletes one item; if that leaves the prescription with nothing on it, cancel it outright. */
    private void removeItemAndCancelIfEmpty(PrescriptionItem item) {
        Long prescriptionId = item.getPrescriptionId();
        prescriptionItemRepository.deleteById(item.getId());

        if (prescriptionItemRepository.findByPrescriptionId(prescriptionId).isEmpty()) {
            prescriptionRepository.findById(prescriptionId).ifPresent(p -> {
                p.setStatus("CANCELLED");
                prescriptionRepository.save(p);
            });
        }
    }

    @PostMapping("/prescription/{id}/dispense")
    @Transactional
    public String dispensePrescription(@PathVariable("id") Long prescriptionId) {
        prescriptionRepository.findById(prescriptionId).ifPresent(prescription -> {
            if (!"PENDING".equals(prescription.getStatus())) return;

            boolean isInpatient = prescription.getAdmissionId() != null;
            if (!isInpatient) {
                // Outpatient gate: refuse to dispense unless the standalone
                // bill exists and has been marked PAID at the counter.
                if (prescription.getOutpatientBillId() == null) return;
                Bill bill = billRepository.findById(prescription.getOutpatientBillId()).orElse(null);
                if (bill == null || !"PAID".equals(bill.getStatus())) return;
            }

            List<PrescriptionItem> items = prescriptionItemRepository.findByPrescriptionId(prescriptionId);
            double totalCost = 0.0;
            StringBuilder description = new StringBuilder("Pharmacy: ");
            boolean first = true;

            for (PrescriptionItem item : items) {
                Medicine medicine = medicineRepository.findById(item.getMedicineId()).orElse(null);
                if (medicine == null) continue;

                int remaining = medicine.getStockUnits() - item.getQuantity();
                medicine.setStockUnits(Math.max(remaining, 0));
                medicineRepository.save(medicine);

                double lineCost = medicine.getUnitPrice() * item.getQuantity();
                totalCost += lineCost;
                if (!first) description.append(", ");
                description.append(medicine.getMedicineName()).append(" x").append(item.getQuantity());
                first = false;
            }

            // Inpatient: auto-log the dispensed cost as a real charge against
            // their active stay — this is what was missing before, the exact
            // bug where a dispensed medicine's cost showed up nowhere.
            if (isInpatient && totalCost > 0) {
                MedicalExpense expense = new MedicalExpense(
                    prescription.getAdmissionId(), description.toString(), "PHARMACY", totalCost
                );
                medicalExpenseRepository.save(expense);
            }

            prescription.setStatus("DISPENSED");
            prescriptionRepository.save(prescription);
        });
        return "redirect:/pharmacy";
    }
}
