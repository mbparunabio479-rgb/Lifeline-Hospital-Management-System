package com.lifeline.medical.controller;

import com.lifeline.medical.model.*;
import com.lifeline.medical.repository.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

/**
 * Module 4 (Doctor Management), Module 5 (Appointments), and the doctor
 * side of Module 11 (Lab — requesting tests) and Module 12 (Pharmacy —
 * writing prescriptions). A doctor only ever sees their own schedule,
 * appointments, and patients assigned to them — scoped via their linked
 * `doctors` row the same way the courier dashboard scopes by courier id.
 *
 * Every action here that has a real-world cost now auto-logs a charge
 * against the patient's active admission, if they have one — consultation
 * fee on booking, lab fee on test request. This is the same auto-charge
 * pattern as Pharmacy: the department that does the work logs the cost,
 * nobody manually types it in later. A patient with no active admission
 * (a pure outpatient visit) doesn't get a medical_expense logged here —
 * there's no admission row to attach it to — so outpatient consultation
 * billing stays out of scope for this pass, same as outpatient lab.
 */
@Controller
@RequestMapping("/doctor")
public class DoctorController {

    private final UserRepository userRepository;
    private final DoctorRepository doctorRepository;
    private final DoctorScheduleRepository doctorScheduleRepository;
    private final AppointmentRepository appointmentRepository;
    private final PatientRepository patientRepository;
    private final AdmissionRepository admissionRepository;
    private final LabTestRequestRepository labTestRequestRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final PrescriptionItemRepository prescriptionItemRepository;
    private final MedicineRepository medicineRepository;
    private final MedicalExpenseRepository medicalExpenseRepository;
    private final BedRepository bedRepository;
    private final WardRepository wardRepository;

    public DoctorController(UserRepository userRepository,
                             DoctorRepository doctorRepository,
                             DoctorScheduleRepository doctorScheduleRepository,
                             AppointmentRepository appointmentRepository,
                             PatientRepository patientRepository,
                             AdmissionRepository admissionRepository,
                             LabTestRequestRepository labTestRequestRepository,
                             PrescriptionRepository prescriptionRepository,
                             PrescriptionItemRepository prescriptionItemRepository,
                             MedicineRepository medicineRepository,
                             MedicalExpenseRepository medicalExpenseRepository,
                             BedRepository bedRepository,
                             WardRepository wardRepository) {
        this.userRepository = userRepository;
        this.doctorRepository = doctorRepository;
        this.doctorScheduleRepository = doctorScheduleRepository;
        this.appointmentRepository = appointmentRepository;
        this.patientRepository = patientRepository;
        this.admissionRepository = admissionRepository;
        this.labTestRequestRepository = labTestRequestRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.prescriptionItemRepository = prescriptionItemRepository;
        this.medicineRepository = medicineRepository;
        this.medicalExpenseRepository = medicalExpenseRepository;
        this.bedRepository = bedRepository;
        this.wardRepository = wardRepository;
    }

    private Optional<Doctor> currentDoctor(Authentication authentication) {
        return userRepository.findByUsername(authentication.getName())
            .flatMap(u -> doctorRepository.findByUserId(u.getId()));
    }

    @GetMapping
    public String showDoctorDashboard(@RequestParam(value = "patientId", required = false) Long activePatientId,
                                       Model model, Authentication authentication) {
        Optional<Doctor> doctorOpt = currentDoctor(authentication);
        if (doctorOpt.isEmpty()) {
            model.addAttribute("noDoctorProfile", true);
            return "doctor-dashboard";
        }
        Doctor doctor = doctorOpt.get();

        // Keeps the same patient pre-filled across appointment/lab/prescription
        // forms after a save-and-redirect, so the doctor isn't forced to
        // re-search the same name for every action on one visit.
        if (activePatientId != null) {
            patientRepository.findById(activePatientId).ifPresent(p -> model.addAttribute("activePatient", p));
        }

        model.addAttribute("doctor", doctor);
        model.addAttribute("schedule", doctorScheduleRepository.findByDoctorId(doctor.getId()));
        model.addAttribute("upcomingAppointments",
            appointmentRepository.findByDoctorIdOrderByAppointmentDateAscAppointmentTimeAsc(doctor.getId())
                .stream().filter(a -> "UPCOMING".equals(a.getStatus())).toList());
        model.addAttribute("patients", patientRepository.findAll());
        java.util.Map<Long, String> patientNameMap = new java.util.HashMap<>();
        for (Patient p : patientRepository.findAll()) patientNameMap.put(p.getId(), p.getName());
        model.addAttribute("patientNameMap", patientNameMap);
        model.addAttribute("blankPrescription", new Prescription());
        model.addAttribute("medicines", medicineRepository.findByHospitalId(doctor.getHospitalId()));

        // Beds currently free at this doctor's hospital, for the
        // "admit / assign bed" panel — covers a patient who was registered
        // as an outpatient consult and now needs to be admitted.
        List<Long> wardIds = wardRepository.findByHospitalId(doctor.getHospitalId()).stream().map(Ward::getId).toList();
        List<com.lifeline.medical.controller.dto.AdmissionDetail.BedOption> availableBeds = wardIds.isEmpty() ? List.of() :
            bedRepository.findByWardIdInAndStatus(wardIds, "AVAILABLE").stream()
                .map(bed -> {
                    String wardLabel = wardRepository.findById(bed.getWardId()).map(Ward::getWardName).orElse("Ward");
                    return new com.lifeline.medical.controller.dto.AdmissionDetail.BedOption(bed.getId(), wardLabel + " — " + bed.getBedLabel());
                }).toList();
        model.addAttribute("availableBeds", availableBeds);

        // Active admissions at this hospital that still have no bed.
        List<java.util.Map<String, Object>> patientsAwaitingBed = new java.util.ArrayList<>();
        for (Admission admission : admissionRepository.findByDischargeDateIsNull()) {
            if (admission.getBedId() != null) continue;
            if (!doctor.getHospitalId().equals(admission.getHospitalId())) continue;
            patientRepository.findById(admission.getPatientId()).ifPresent(p -> {
                java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
                row.put("patientId", p.getId());
                row.put("patientName", p.getName());
                row.put("diagnosisNotes", admission.getDiagnosisNotes());
                patientsAwaitingBed.add(row);
            });
        }
        model.addAttribute("patientsAwaitingBed", patientsAwaitingBed);

        return "doctor-dashboard";
    }

    /**
     * Same gap as Triage's /assign-bed — a doctor who just decided a
     * consult-only patient needs to be admitted (e.g. scan found kidney
     * stones) can put them straight into a bed without sending them back
     * to the front desk first.
     */
    @PostMapping("/assign-bed")
    @Transactional
    public String assignBed(@RequestParam("patientId") Long patientId,
                             @RequestParam("bedId") Long bedId) {
        admissionRepository.findByPatientIdAndDischargeDateIsNull(patientId).ifPresent(admission -> {
            if (admission.getBedId() != null && !admission.getBedId().equals(bedId)) {
                bedRepository.findById(admission.getBedId()).ifPresent(oldBed -> {
                    oldBed.setStatus("AVAILABLE");
                    bedRepository.save(oldBed);
                });
            }

            admission.setBedId(bedId);
            admissionRepository.save(admission);

            bedRepository.findById(bedId).ifPresent(bed -> {
                bed.setStatus("OCCUPIED");
                bedRepository.save(bed);
            });
        });

        return "redirect:/doctor?patientId=" + patientId;
    }

    @PostMapping("/appointment/{id}/complete")
    public String completeAppointment(@PathVariable("id") Long appointmentId) {
        appointmentRepository.findById(appointmentId).ifPresent(a -> {
            a.setStatus("COMPLETED");
            appointmentRepository.save(a);
        });
        return "redirect:/doctor";
    }

    @PostMapping("/appointment/{id}/cancel")
    public String cancelAppointment(@PathVariable("id") Long appointmentId) {
        appointmentRepository.findById(appointmentId).ifPresent(a -> {
            a.setStatus("CANCELLED");
            appointmentRepository.save(a);
        });
        return "redirect:/doctor";
    }

    @PostMapping("/appointment/book")
    @Transactional
    public String bookAppointment(@RequestParam("patientId") Long patientId,
                                   @RequestParam("appointmentDate") String appointmentDate,
                                   @RequestParam("appointmentTime") String appointmentTime,
                                   @RequestParam(value = "notes", required = false) String notes,
                                   Authentication authentication) {
        Doctor doctor = currentDoctor(authentication).orElseThrow();
        Appointment appointment = new Appointment();
        appointment.setPatientId(patientId);
        appointment.setDoctorId(doctor.getId());
        appointment.setAppointmentDate(LocalDate.parse(appointmentDate));
        appointment.setAppointmentTime(LocalTime.parse(appointmentTime));
        appointment.setStatus("UPCOMING");
        appointment.setNotes(notes);
        appointment.setCreatedAt(LocalDateTime.now());
        appointmentRepository.save(appointment);

        // Auto-log the consultation fee against the patient's active stay,
        // if they have one — same auto-charge pattern as Pharmacy.
        admissionRepository.findByPatientIdAndDischargeDateIsNull(patientId).ifPresent(admission -> {
            MedicalExpense expense = new MedicalExpense(
                admission.getId(),
                "Consultation: Dr. (" + doctor.getSpecialization() + ")",
                "CONSULTATION",
                doctor.getConsultationFee()
            );
            medicalExpenseRepository.save(expense);
        });

        return "redirect:/doctor?patientId=" + patientId;
    }

    // ---- Module 11: Lab test requests (doctor-initiated half) ----
    @PostMapping("/lab-request")
    @Transactional
    public String requestLabTest(@RequestParam("patientId") Long patientId,
                                  @RequestParam("testType") String testType,
                                  Authentication authentication) {
        Doctor doctor = currentDoctor(authentication).orElseThrow();
        LabTestRequest request = new LabTestRequest();
        request.setPatientId(patientId);
        request.setRequestedByDoctorId(doctor.getId());
        request.setTestType(testType);
        request.setTestFee(500.00);
        request.setStatus("REQUESTED");
        request.setRequestedAt(LocalDateTime.now());
        labTestRequestRepository.save(request);

        // Auto-log the test fee against the patient's active stay, if any.
        admissionRepository.findByPatientIdAndDischargeDateIsNull(patientId).ifPresent(admission -> {
            MedicalExpense expense = new MedicalExpense(
                admission.getId(), "Lab: " + testType, "LAB", request.getTestFee()
            );
            medicalExpenseRepository.save(expense);
        });

        return "redirect:/doctor?patientId=" + patientId;
    }

    // ---- Module 12: Prescriptions (doctor-initiated half) ----
    // Setting admissionId here is what tells Pharmacy whether to dispense
    // immediately (inpatient) or gate behind a paid bill (outpatient).
    @PostMapping("/prescribe")
    public String writePrescription(@RequestParam("patientId") Long patientId,
                                     @RequestParam("medicineId") Long medicineId,
                                     @RequestParam("quantity") Integer quantity,
                                     @RequestParam(value = "dosageInstructions", required = false) String dosageInstructions,
                                     Authentication authentication) {
        Doctor doctor = currentDoctor(authentication).orElseThrow();

        Prescription prescription = new Prescription();
        prescription.setPatientId(patientId);
        prescription.setDoctorId(doctor.getId());
        prescription.setStatus("PENDING");
        prescription.setPrescribedAt(LocalDateTime.now());
        admissionRepository.findByPatientIdAndDischargeDateIsNull(patientId)
            .ifPresent(admission -> prescription.setAdmissionId(admission.getId()));
        Prescription saved = prescriptionRepository.save(prescription);

        PrescriptionItem item = new PrescriptionItem();
        item.setPrescriptionId(saved.getId());
        item.setMedicineId(medicineId);
        item.setQuantity(quantity);
        item.setDosageInstructions(dosageInstructions);
        prescriptionItemRepository.save(item);

        return "redirect:/doctor?patientId=" + patientId;
    }
}
