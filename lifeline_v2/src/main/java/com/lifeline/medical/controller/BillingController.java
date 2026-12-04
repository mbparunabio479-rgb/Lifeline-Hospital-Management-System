package com.lifeline.medical.controller;

import com.lifeline.medical.model.*;
import com.lifeline.medical.repository.*;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * Module 13 (Billing) + Module 14 (Insurance) — the Billing Counter.
 *
 * Workflow: cashier looks a patient up by ID or by typing their name,
 * sees every charge already auto-logged by Pharmacy/Lab/Doctor against
 * that patient's admissions (plus a computed room charge once a stay is
 * closed), generates one consolidated bill, and takes payment — either
 * the whole remaining balance in one go, or just a subset of line items
 * (e.g. only the pharmacy portion) while the rest stays open.
 *
 * IMPORTANT: "generate" only ever bills charges that have never been
 * billed before (medical_expense.bill_id == null). A charge that's
 * already sitting on an existing bill — paid, partially paid, or not —
 * never gets pulled into a second bill. This is what stops a second
 * "Generate Bill" click after a partial payment from re-charging the
 * patient for the same things twice.
 */
@Controller
@RequestMapping("/billing")
public class BillingController {

    private final BillRepository billRepository;
    private final BillLineItemRepository billLineItemRepository;
    private final PaymentRepository paymentRepository;
    private final InsurancePolicyRepository insurancePolicyRepository;
    private final InsuranceClaimRepository insuranceClaimRepository;
    private final PatientRepository patientRepository;
    private final AdmissionRepository admissionRepository;
    private final MedicalExpenseRepository medicalExpenseRepository;
    private final BedRepository bedRepository;
    private final WardRepository wardRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final PrescriptionItemRepository prescriptionItemRepository;
    private final MedicineRepository medicineRepository;

    public BillingController(BillRepository billRepository,
                              BillLineItemRepository billLineItemRepository,
                              PaymentRepository paymentRepository,
                              InsurancePolicyRepository insurancePolicyRepository,
                              InsuranceClaimRepository insuranceClaimRepository,
                              PatientRepository patientRepository,
                              AdmissionRepository admissionRepository,
                              MedicalExpenseRepository medicalExpenseRepository,
                              BedRepository bedRepository,
                              WardRepository wardRepository,
                              PrescriptionRepository prescriptionRepository,
                              PrescriptionItemRepository prescriptionItemRepository,
                              MedicineRepository medicineRepository) {
        this.billRepository = billRepository;
        this.billLineItemRepository = billLineItemRepository;
        this.paymentRepository = paymentRepository;
        this.insurancePolicyRepository = insurancePolicyRepository;
        this.insuranceClaimRepository = insuranceClaimRepository;
        this.patientRepository = patientRepository;
        this.admissionRepository = admissionRepository;
        this.medicalExpenseRepository = medicalExpenseRepository;
        this.bedRepository = bedRepository;
        this.wardRepository = wardRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.prescriptionItemRepository = prescriptionItemRepository;
        this.medicineRepository = medicineRepository;
    }

    @GetMapping
    public String showCounter(Model model) {
        addNetworkWideBills(model);
        return "billing-dashboard";
    }

    /**
     * Single search box: a number is treated as a patient ID (exact),
     * anything else is matched against name (partial) or phone (partial)
     * via the same search used elsewhere in the app. Zero matches shows
     * an error; one match jumps straight to their account; several show
     * a pick-list so the cashier can disambiguate.
     */
    @GetMapping("/find")
    public String findPatient(@RequestParam("query") String query, Model model) {
        String trimmed = query == null ? "" : query.trim();

        if (trimmed.matches("\\d+")) {
            Long id = Long.parseLong(trimmed);
            Patient patient = patientRepository.findById(id).orElse(null);
            if (patient == null) {
                model.addAttribute("lookupError", "No patient found with ID " + id);
                addNetworkWideBills(model);
                return "billing-dashboard";
            }
            return lookupPatient(id, model);
        }

        List<Patient> matches = patientRepository.searchByNameOrPhone(trimmed);
        if (matches.isEmpty()) {
            model.addAttribute("lookupError", "No patient found matching \"" + trimmed + "\"");
            addNetworkWideBills(model);
            return "billing-dashboard";
        }
        if (matches.size() == 1) {
            return lookupPatient(matches.get(0).getId(), model);
        }

        model.addAttribute("searchResults", matches);
        addNetworkWideBills(model);
        return "billing-dashboard";
    }

    /**
     * Cashier types/picks a patient ID and looks up every charge across
     * that patient's admissions that hasn't been billed yet, plus a live
     * room-charge estimate for a closed stay, plus every bill already
     * generated for them (open or paid) with its remaining balance.
     */
    @GetMapping("/lookup")
    public String lookupPatient(@RequestParam("patientId") Long patientId, Model model) {
        Patient patient = patientRepository.findById(patientId).orElse(null);
        if (patient == null) {
            model.addAttribute("lookupError", "No patient found with ID " + patientId);
            addNetworkWideBills(model);
            return "billing-dashboard";
        }

        List<Admission> admissions = admissionRepository.findByPatientIdOrderByAdmissionDateDesc(patientId);
        List<Map<String, Object>> unpaidByAdmission = new java.util.ArrayList<>();
        double grandTotal = 0.0;

        for (Admission admission : admissions) {
            // Only charges never yet attached to any bill — this is the
            // "still needs to be billed" preview, not "still owed".
            List<MedicalExpense> unbilled = medicalExpenseRepository.findByAdmissionIdAndPaidStatus(admission.getId(), "UNPAID")
                .stream().filter(e -> e.getBillId() == null).toList();

            Double roomCharge = computeRoomCharge(admission);
            boolean roomAlreadyBilled = roomChargeAlreadyBilled(admission);
            if (roomAlreadyBilled) roomCharge = null;

            if (unbilled.isEmpty() && (roomCharge == null || roomCharge <= 0)) continue;

            double admissionTotal = unbilled.stream().mapToDouble(MedicalExpense::getAmount).sum();
            if (roomCharge != null) admissionTotal += roomCharge;
            grandTotal += admissionTotal;

            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("admission", admission);
            row.put("unpaidExpenses", unbilled);
            row.put("roomCharge", roomCharge);
            row.put("admissionTotal", admissionTotal);
            unpaidByAdmission.add(row);
        }

        // Bills already generated for this patient, with remaining balance
        // and per-item paid/unpaid state so the cashier can pay the whole
        // thing or just a subset of items.
        List<Bill> patientBills = billRepository.findByPatientIdOrderByGeneratedAtDesc(patientId);
        List<Map<String, Object>> billRows = patientBills.stream().map(this::buildBillRow).toList();

        // Outpatient prescriptions (no admission) that Pharmacy is waiting
        // on a bill for, before it'll dispense. This is the missing link
        // that used to leave outpatient scripts stuck forever — Pharmacy
        // said "send to Billing first" but nothing in Billing could
        // actually generate that bill.
        List<Map<String, Object>> pendingOutpatientPrescriptions = new java.util.ArrayList<>();
        for (Prescription p : prescriptionRepository.findByPatientIdOrderByPrescribedAtDesc(patientId)) {
            if (p.getAdmissionId() != null || p.getOutpatientBillId() != null || !"PENDING".equals(p.getStatus())) continue;
            List<PrescriptionItem> items = prescriptionItemRepository.findByPrescriptionId(p.getId());
            double total = items.stream().mapToDouble(item -> {
                Medicine med = medicineRepository.findById(item.getMedicineId()).orElse(null);
                return med != null ? med.getUnitPrice() * item.getQuantity() : 0.0;
            }).sum();
            if (total <= 0) continue;

            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("prescription", p);
            row.put("total", total);
            pendingOutpatientPrescriptions.add(row);
        }
        model.addAttribute("pendingOutpatientPrescriptions", pendingOutpatientPrescriptions);

        model.addAttribute("lookupPatient", patient);
        model.addAttribute("unpaidByAdmission", unpaidByAdmission);
        model.addAttribute("grandTotal", grandTotal);
        model.addAttribute("insurancePolicies", insurancePolicyRepository.findByPatientId(patientId));
        model.addAttribute("patientBills", billRows);

        addNetworkWideBills(model);
        return "billing-dashboard";
    }

    private Map<String, Object> buildBillRow(Bill bill) {
        List<BillLineItem> items = billLineItemRepository.findByBillId(bill.getId());
        double paidAmount = items.stream().filter(i -> "PAID".equals(i.getPaidStatus())).mapToDouble(BillLineItem::getAmount).sum();
        double totalPaid = paymentRepository.findByBillId(bill.getId()).stream().mapToDouble(Payment::getAmountPaid).sum();
        double remaining = Math.max(0.0, bill.getTotalAmount() - totalPaid);

        Map<String, Object> row = new java.util.LinkedHashMap<>();
        row.put("bill", bill);
        row.put("lineItems", items);
        row.put("paidAmount", paidAmount);
        row.put("totalPaid", totalPaid);
        row.put("remaining", remaining);
        return row;
    }

    private boolean roomChargeAlreadyBilled(Admission admission) {
        String roomDescription = "Room charge — Admission #" + admission.getId();
        return billLineItemRepository.findAll().stream()
            .anyMatch(li -> roomDescription.equals(li.getDescription()));
    }

    /**
     * Nights stayed × the occupied ward's daily rate — but only for a
     * DISCHARGED admission. An active stay's night count is still moving,
     * so billing it now and then again at actual discharge would double
     * count nights already charged; the room line only appears once the
     * stay is closed and the final night count is fixed.
     */
    private Double computeRoomCharge(Admission admission) {
        if (admission.getBedId() == null) return null;
        if (admission.getDischargeDate() == null) return null;
        Bed bed = bedRepository.findById(admission.getBedId()).orElse(null);
        if (bed == null) return null;
        Ward ward = wardRepository.findById(bed.getWardId()).orElse(null);
        if (ward == null) return null;

        long nights = Math.max(1, ChronoUnit.DAYS.between(admission.getAdmissionDate(), admission.getDischargeDate()));
        return nights * ward.getDailyRate();
    }

    /**
     * Generates one consolidated bill from every charge across a
     * patient's admissions that has never been billed before (room charge
     * included). Charges already sitting on an earlier bill — paid or
     * not — are skipped, so calling this again after a partial payment
     * tops up with only what's genuinely new instead of re-billing
     * everything from scratch.
     */
    @PostMapping("/generate")
    @Transactional
    public String generateConsolidatedBill(@RequestParam("patientId") Long patientId) {
        List<Admission> admissions = admissionRepository.findByPatientIdOrderByAdmissionDateDesc(patientId);

        double unbilledTotal = 0.0;
        List<MedicalExpense> allUnbilled = new java.util.ArrayList<>();
        Long latestAdmissionId = null;
        boolean anyRoomChargeDue = false;

        for (Admission admission : admissions) {
            List<MedicalExpense> unbilled = medicalExpenseRepository.findByAdmissionIdAndPaidStatus(admission.getId(), "UNPAID")
                .stream().filter(e -> e.getBillId() == null).toList();
            allUnbilled.addAll(unbilled);
            unbilledTotal += unbilled.stream().mapToDouble(MedicalExpense::getAmount).sum();
            if (!unbilled.isEmpty() && latestAdmissionId == null) latestAdmissionId = admission.getId();

            Double roomCharge = computeRoomCharge(admission);
            if (roomCharge != null && roomCharge > 0 && !roomChargeAlreadyBilled(admission)) {
                anyRoomChargeDue = true;
                if (latestAdmissionId == null) latestAdmissionId = admission.getId();
            }
        }

        if (unbilledTotal <= 0 && !anyRoomChargeDue) return "redirect:/billing/lookup?patientId=" + patientId;

        Bill bill = new Bill();
        bill.setAdmissionId(latestAdmissionId);
        bill.setPatientId(patientId);
        bill.setTotalAmount(unbilledTotal);
        bill.setStatus("UNPAID");
        bill.setGeneratedAt(LocalDateTime.now());
        Bill savedBill = billRepository.save(bill);

        double finalTotal = unbilledTotal;

        for (MedicalExpense expense : allUnbilled) {
            BillLineItem item = new BillLineItem();
            item.setBillId(savedBill.getId());
            item.setDescription(expense.getChargeDescription());
            item.setCategory(mapCategory(expense.getCategory()));
            item.setAmount(expense.getAmount());
            item.setPaidStatus("UNPAID");
            item.setMedicalExpenseId(expense.getId());
            billLineItemRepository.save(item);

            expense.setBillId(savedBill.getId());
            medicalExpenseRepository.save(expense);
        }

        for (Admission admission : admissions) {
            Double roomCharge = computeRoomCharge(admission);
            if (roomCharge == null || roomCharge <= 0) continue;
            if (roomChargeAlreadyBilled(admission)) continue;

            BillLineItem roomItem = new BillLineItem();
            roomItem.setBillId(savedBill.getId());
            roomItem.setDescription("Room charge — Admission #" + admission.getId());
            roomItem.setCategory("ROOM");
            roomItem.setAmount(roomCharge);
            roomItem.setPaidStatus("UNPAID");
            billLineItemRepository.save(roomItem);
            finalTotal += roomCharge;
        }

        bill.setTotalAmount(finalTotal);
        billRepository.save(bill);

        return "redirect:/billing/lookup?patientId=" + patientId;
    }

    private String mapCategory(String expenseCategory) {
        if ("PHARMACY".equals(expenseCategory)) return "MEDICINE";
        return expenseCategory;
    }

    /**
     * Pays the whole remaining balance on a bill in one shot — computed
     * server-side from existing payments, so the cashier never has to do
     * that subtraction by hand (or risk re-typing the original total).
     */
    @PostMapping("/{billId}/pay-remaining")
    @Transactional
    public String payRemainingBalance(@PathVariable("billId") Long billId,
                                       @RequestParam("paymentMethod") String paymentMethod) {
        Bill bill = billRepository.findById(billId).orElseThrow();
        double alreadyPaid = paymentRepository.findByBillId(billId).stream().mapToDouble(Payment::getAmountPaid).sum();
        double remaining = bill.getTotalAmount() - alreadyPaid;
        if (remaining <= 0) return "redirect:/billing/lookup?patientId=" + bill.getPatientId();

        return applyPayment(bill, remaining, paymentMethod, true);
    }

    /**
     * Free-text partial payment for a custom amount — still useful when a
     * patient pays, say, an odd amount towards the balance rather than a
     * specific set of items.
     */
    @PostMapping("/{billId}/pay")
    @Transactional
    public String recordPayment(@PathVariable("billId") Long billId,
                                 @RequestParam("amountPaid") Double amountPaid,
                                 @RequestParam("paymentMethod") String paymentMethod) {
        Bill bill = billRepository.findById(billId).orElseThrow();
        double alreadyPaid = paymentRepository.findByBillId(billId).stream().mapToDouble(Payment::getAmountPaid).sum();
        double remaining = bill.getTotalAmount() - alreadyPaid;
        double amountToApply = Math.min(amountPaid, Math.max(0, remaining));
        boolean settlesBill = amountToApply >= remaining;

        return applyPayment(bill, amountToApply, paymentMethod, settlesBill);
    }

    /**
     * Pays only the selected line items (e.g. just the pharmacy charge,
     * leaving lab/room open). Each selected item — and the medical_expense
     * it came from, if any — is marked PAID individually; the bill's
     * status reflects whether anything is still outstanding afterwards.
     */
    @PostMapping("/{billId}/pay-items")
    @Transactional
    public String payLineItems(@PathVariable("billId") Long billId,
                                @RequestParam("lineItemIds") List<Long> lineItemIds,
                                @RequestParam("paymentMethod") String paymentMethod) {
        Bill bill = billRepository.findById(billId).orElseThrow();

        List<BillLineItem> selected = billLineItemRepository.findByBillIdAndPaidStatus(billId, "UNPAID").stream()
            .filter(item -> lineItemIds.contains(item.getId()))
            .toList();
        if (selected.isEmpty()) return "redirect:/billing/lookup?patientId=" + bill.getPatientId();

        double amount = selected.stream().mapToDouble(BillLineItem::getAmount).sum();

        for (BillLineItem item : selected) {
            item.setPaidStatus("PAID");
            billLineItemRepository.save(item);

            if (item.getMedicalExpenseId() != null) {
                medicalExpenseRepository.findById(item.getMedicalExpenseId()).ifPresent(expense -> {
                    expense.setPaidStatus("PAID");
                    medicalExpenseRepository.save(expense);
                });
            }
        }

        Payment payment = new Payment();
        payment.setBillId(billId);
        payment.setAmountPaid(amount);
        payment.setPaymentMethod(paymentMethod);
        payment.setPaidAt(LocalDateTime.now());
        paymentRepository.save(payment);

        boolean anyUnpaidLeft = !billLineItemRepository.findByBillIdAndPaidStatus(billId, "UNPAID").isEmpty();
        bill.setStatus(anyUnpaidLeft ? "PARTIALLY_PAID" : "PAID");
        billRepository.save(bill);

        return "redirect:/billing/lookup?patientId=" + bill.getPatientId();
    }

    /** Shared settlement logic for both the custom-amount and pay-remaining flows. */
    private String applyPayment(Bill bill, double amountToApply, String paymentMethod, boolean settlesBill) {
        Payment payment = new Payment();
        payment.setBillId(bill.getId());
        payment.setAmountPaid(amountToApply);
        payment.setPaymentMethod(paymentMethod);
        payment.setPaidAt(LocalDateTime.now());
        paymentRepository.save(payment);

        if (settlesBill) {
            // The whole balance just got settled — flip every remaining
            // UNPAID line item (and the medical_expense behind it) to PAID.
            for (BillLineItem item : billLineItemRepository.findByBillIdAndPaidStatus(bill.getId(), "UNPAID")) {
                item.setPaidStatus("PAID");
                billLineItemRepository.save(item);
                if (item.getMedicalExpenseId() != null) {
                    medicalExpenseRepository.findById(item.getMedicalExpenseId()).ifPresent(expense -> {
                        expense.setPaidStatus("PAID");
                        medicalExpenseRepository.save(expense);
                    });
                }
            }
            bill.setStatus("PAID");
        } else if (amountToApply > 0) {
            bill.setStatus("PARTIALLY_PAID");
        }
        billRepository.save(bill);

        return "redirect:/billing/lookup?patientId=" + bill.getPatientId();
    }

    /**
     * Itemized receipt for one bill, grouped into Admission (room nights
     * + doctor consultation), Pharmacy, Lab, and Other — so it reads like
     * a real hospital receipt instead of one flat list.
     */
    @GetMapping("/{billId}/receipt")
    public String showReceipt(@PathVariable("billId") Long billId, Model model) {
        Bill bill = billRepository.findById(billId).orElseThrow();
        Patient patient = patientRepository.findById(bill.getPatientId()).orElse(null);
        List<BillLineItem> items = billLineItemRepository.findByBillId(billId);

        List<BillLineItem> admissionItems = items.stream()
            .filter(i -> "ROOM".equals(i.getCategory()) || "CONSULTATION".equals(i.getCategory())).toList();
        List<BillLineItem> pharmacyItems = items.stream()
            .filter(i -> "MEDICINE".equals(i.getCategory()) || "PHARMACY".equals(i.getCategory())).toList();
        List<BillLineItem> labItems = items.stream().filter(i -> "LAB".equals(i.getCategory())).toList();
        List<BillLineItem> otherItems = items.stream()
            .filter(i -> !"ROOM".equals(i.getCategory()) && !"CONSULTATION".equals(i.getCategory())
                && !"MEDICINE".equals(i.getCategory()) && !"PHARMACY".equals(i.getCategory()) && !"LAB".equals(i.getCategory()))
            .toList();

        double totalPaid = paymentRepository.findByBillId(billId).stream().mapToDouble(Payment::getAmountPaid).sum();

        model.addAttribute("bill", bill);
        model.addAttribute("patient", patient);
        model.addAttribute("admissionItems", admissionItems);
        model.addAttribute("admissionSubtotal", admissionItems.stream().mapToDouble(BillLineItem::getAmount).sum());
        model.addAttribute("pharmacyItems", pharmacyItems);
        model.addAttribute("pharmacySubtotal", pharmacyItems.stream().mapToDouble(BillLineItem::getAmount).sum());
        model.addAttribute("labItems", labItems);
        model.addAttribute("labSubtotal", labItems.stream().mapToDouble(BillLineItem::getAmount).sum());
        model.addAttribute("otherItems", otherItems);
        model.addAttribute("otherSubtotal", otherItems.stream().mapToDouble(BillLineItem::getAmount).sum());
        model.addAttribute("totalPaid", totalPaid);
        model.addAttribute("remaining", Math.max(0.0, bill.getTotalAmount() - totalPaid));
        model.addAttribute("payments", paymentRepository.findByBillId(billId));

        return "bill-receipt";
    }

    /**
     * Generates a standalone bill for an OUTPATIENT prescription (one with
     * no admissionId) and links it back to that prescription — this is the
     * gate Pharmacy checks before it will dispense a walk-in's medicine.
     */
    @PostMapping("/outpatient-prescription/{prescriptionId}/generate-bill")
    @Transactional
    public String generateOutpatientBill(@PathVariable("prescriptionId") Long prescriptionId,
                                          @RequestParam("amount") Double amount) {
        Prescription prescription = prescriptionRepository.findById(prescriptionId).orElseThrow();
        if (prescription.getAdmissionId() != null) {
            return "redirect:/billing";
        }

        Bill bill = new Bill();
        bill.setPatientId(prescription.getPatientId());
        bill.setTotalAmount(amount);
        bill.setStatus("UNPAID");
        bill.setGeneratedAt(LocalDateTime.now());
        Bill savedBill = billRepository.save(bill);

        BillLineItem item = new BillLineItem();
        item.setBillId(savedBill.getId());
        item.setDescription("Outpatient pharmacy — Prescription #" + prescriptionId);
        item.setCategory("MEDICINE");
        item.setAmount(amount);
        item.setPaidStatus("UNPAID");
        billLineItemRepository.save(item);

        prescription.setOutpatientBillId(savedBill.getId());
        prescriptionRepository.save(prescription);

        return "redirect:/billing/lookup?patientId=" + prescription.getPatientId();
    }

    // ---- Module 14: Insurance ----
    @PostMapping("/insurance/add-policy")
    public String addPolicy(@RequestParam("patientId") Long patientId,
                             @RequestParam("policyNumber") String policyNumber,
                             @RequestParam("providerName") String providerName,
                             @RequestParam("coverageAmount") Double coverageAmount) {
        InsurancePolicy policy = new InsurancePolicy();
        policy.setPatientId(patientId);
        policy.setPolicyNumber(policyNumber);
        policy.setProviderName(providerName);
        policy.setCoverageAmount(coverageAmount);
        insurancePolicyRepository.save(policy);
        return "redirect:/billing/lookup?patientId=" + patientId;
    }

    @PostMapping("/insurance/submit-claim")
    public String submitClaim(@RequestParam("policyId") Long policyId,
                               @RequestParam("billId") Long billId,
                               @RequestParam("claimAmount") Double claimAmount) {
        InsuranceClaim claim = new InsuranceClaim();
        claim.setPolicyId(policyId);
        claim.setBillId(billId);
        claim.setClaimAmount(claimAmount);
        claim.setStatus("SUBMITTED");
        claim.setSubmittedAt(LocalDateTime.now());
        insuranceClaimRepository.save(claim);
        return "redirect:/billing";
    }

    @PostMapping("/insurance/claim/{id}/approve")
    public String approveClaim(@PathVariable("id") Long claimId) {
        insuranceClaimRepository.findById(claimId).ifPresent(c -> {
            c.setStatus("APPROVED");
            insuranceClaimRepository.save(c);
        });
        return "redirect:/billing";
    }

    @PostMapping("/insurance/claim/{id}/reject")
    public String rejectClaim(@PathVariable("id") Long claimId) {
        insuranceClaimRepository.findById(claimId).ifPresent(c -> {
            c.setStatus("REJECTED");
            insuranceClaimRepository.save(c);
        });
        return "redirect:/billing";
    }

    private void addNetworkWideBills(Model model) {
        List<Bill> unpaidBills = billRepository.findByStatusNot("PAID");
        List<Map<String, Object>> enriched = unpaidBills.stream().map(b -> {
            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("bill", b);
            row.put("patientName", null);
            patientRepository.findById(b.getPatientId()).ifPresent(p -> row.put("patientName", p.getName()));
            row.put("lineItems", billLineItemRepository.findByBillId(b.getId()));
            return row;
        }).toList();
        model.addAttribute("unpaidBills", enriched);
    }
}
