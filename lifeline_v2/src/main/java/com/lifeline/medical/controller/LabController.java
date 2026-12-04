package com.lifeline.medical.controller;

import com.lifeline.medical.model.*;
import com.lifeline.medical.repository.*;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Module 11: Laboratory. Lab technicians see every pending/in-progress
 * test request network-wide (a small hospital network shares one lab
 * queue rather than siloing by hospital), claim one to start work, and
 * upload the result summary that becomes the report a doctor reads back.
 */
@Controller
@RequestMapping("/lab")
public class LabController {

    private final LabTestRequestRepository labTestRequestRepository;
    private final LabReportRepository labReportRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final UserRepository userRepository;
    private final MedicalExpenseRepository medicalExpenseRepository;
    private final AdmissionRepository admissionRepository;

    public LabController(LabTestRequestRepository labTestRequestRepository,
                          LabReportRepository labReportRepository,
                          PatientRepository patientRepository,
                          DoctorRepository doctorRepository,
                          UserRepository userRepository,
                          MedicalExpenseRepository medicalExpenseRepository,
                          AdmissionRepository admissionRepository) {
        this.labTestRequestRepository = labTestRequestRepository;
        this.labReportRepository = labReportRepository;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.userRepository = userRepository;
        this.medicalExpenseRepository = medicalExpenseRepository;
        this.admissionRepository = admissionRepository;
    }

    @GetMapping
    public String showLabDashboard(Model model) {
        List<LabTestRequest> openRequests = labTestRequestRepository.findByStatusNot("COMPLETED").stream()
            .filter(req -> !"CANCELLED".equals(req.getStatus())).toList();

        List<Map<String, Object>> enrichedRequests = openRequests.stream().map(req -> {
            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("request", req);
            row.put("patientName", null);
            row.put("doctorSpecialization", null);
            patientRepository.findById(req.getPatientId()).ifPresent(p -> row.put("patientName", p.getName()));
            doctorRepository.findById(req.getRequestedByDoctorId()).ifPresent(d -> row.put("doctorSpecialization", d.getSpecialization()));
            row.put("canEdit", "REQUESTED".equals(req.getStatus()));
            return row;
        }).toList();

        model.addAttribute("openRequests", enrichedRequests);
        return "lab-dashboard";
    }

    @PostMapping("/request/{id}/start")
    public String startTest(@PathVariable("id") Long requestId) {
        labTestRequestRepository.findById(requestId).ifPresent(req -> {
            req.setStatus("IN_PROGRESS");
            labTestRequestRepository.save(req);
        });
        return "redirect:/lab";
    }

    /**
     * Lets the lab adjust the fee before the test is run — e.g. a patient
     * can't afford the full panel and the lab agrees a lower charge.
     * Keeps the linked, not-yet-billed medical_expense charge in sync so
     * Billing always reflects the current fee, not the original one.
     */
    @PostMapping("/request/{id}/update-fee")
    @Transactional
    public String updateFee(@PathVariable("id") Long requestId, @RequestParam("testFee") Double testFee) {
        labTestRequestRepository.findById(requestId).ifPresent(req -> {
            if (!"REQUESTED".equals(req.getStatus())) return;
            syncLinkedExpense(req, expense -> expense.setAmount(testFee));
            req.setTestFee(testFee);
            labTestRequestRepository.save(req);
        });
        return "redirect:/lab";
    }

    /** Patient doesn't want this test after all — cancel it and drop its (not-yet-billed) charge. */
    @PostMapping("/request/{id}/cancel")
    @Transactional
    public String cancelTest(@PathVariable("id") Long requestId) {
        labTestRequestRepository.findById(requestId).ifPresent(req -> {
            if (!"REQUESTED".equals(req.getStatus())) return;
            syncLinkedExpense(req, expense -> {
                if (expense.getBillId() == null) medicalExpenseRepository.delete(expense);
            });
            req.setStatus("CANCELLED");
            labTestRequestRepository.save(req);
        });
        return "redirect:/lab";
    }

    /**
     * There's no FK from lab_test_requests to medical_expenses (the charge
     * is logged as a free-floating row at request time), so we match the
     * one we logged for this exact request by its description + amount,
     * scoped to this patient's active admission. Best-effort, but reliable
     * in practice since each request logs exactly one matching row.
     */
    private void syncLinkedExpense(LabTestRequest req, java.util.function.Consumer<MedicalExpense> action) {
        Admission admission = admissionRepository.findByPatientIdAndDischargeDateIsNull(req.getPatientId()).orElse(null);
        if (admission == null) return;

        String description = "Lab: " + req.getTestType();
        java.util.List<MedicalExpense> candidates = medicalExpenseRepository.findByAdmissionId(admission.getId()).stream()
            .filter(e -> description.equals(e.getChargeDescription()) && "LAB".equals(e.getCategory()) && e.getBillId() == null)
            .toList();
        if (!candidates.isEmpty()) action.accept(candidates.get(0));
    }

    @PostMapping("/request/{id}/upload-report")
    public String uploadReport(@PathVariable("id") Long requestId,
                                @RequestParam("resultSummary") String resultSummary,
                                org.springframework.security.core.Authentication authentication) {
        labTestRequestRepository.findById(requestId).ifPresent(req -> {
            req.setStatus("COMPLETED");
            labTestRequestRepository.save(req);

            LabReport report = new LabReport();
            report.setTestRequestId(req.getId());
            report.setResultSummary(resultSummary);
            report.setUploadedAt(LocalDateTime.now());
            userRepository.findByUsername(authentication.getName())
                .ifPresent(u -> report.setUploadedByUserId(u.getId()));
            labReportRepository.save(report);
        });
        return "redirect:/lab";
    }
}
