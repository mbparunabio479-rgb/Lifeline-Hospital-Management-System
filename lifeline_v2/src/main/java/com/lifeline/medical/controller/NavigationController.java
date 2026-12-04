package com.lifeline.medical.controller;

import com.lifeline.medical.controller.dto.AdmissionDetail;
import com.lifeline.medical.controller.dto.PatientSummary;
import com.lifeline.medical.engine.RecipientCandidate;
import com.lifeline.medical.model.*;
import com.lifeline.medical.repository.*;
import com.lifeline.medical.service.AllocationService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Controller
public class NavigationController {

    private final HospitalRepository hospitalRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final PatientRepository patientRepository;
    private final AdmissionRepository admissionRepository;
    private final UserRepository userRepository;
    private final MedicalExpenseRepository medicalExpenseRepository;
    private final CourierRepository courierRepository;
    private final TransitMissionRepository transitMissionRepository;
    private final AuditLedgerRepository auditLedgerRepository;
    private final MatchNotificationRepository matchNotificationRepository;
    private final RecipientRequestRepository recipientRequestRepository;
    private final AllocationService allocationService;
    private final DoctorRepository doctorRepository;
    private final BedRepository bedRepository;
    private final WardRepository wardRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final PrescriptionItemRepository prescriptionItemRepository;
    private final MedicineRepository medicineRepository;
    private final LabTestRequestRepository labTestRequestRepository;
    private final LabReportRepository labReportRepository;
    private final AppointmentRepository appointmentRepository;

    public NavigationController(HospitalRepository hospitalRepository,
                                 InventoryItemRepository inventoryItemRepository,
                                 PatientRepository patientRepository,
                                 AdmissionRepository admissionRepository,
                                 UserRepository userRepository,
                                 MedicalExpenseRepository medicalExpenseRepository,
                                 CourierRepository courierRepository,
                                 TransitMissionRepository transitMissionRepository,
                                 AuditLedgerRepository auditLedgerRepository,
                                 MatchNotificationRepository matchNotificationRepository,
                                 RecipientRequestRepository recipientRequestRepository,
                                 AllocationService allocationService,
                                 DoctorRepository doctorRepository,
                                 BedRepository bedRepository,
                                 WardRepository wardRepository,
                                 PrescriptionRepository prescriptionRepository,
                                 PrescriptionItemRepository prescriptionItemRepository,
                                 MedicineRepository medicineRepository,
                                 LabTestRequestRepository labTestRequestRepository,
                                 LabReportRepository labReportRepository,
                                 AppointmentRepository appointmentRepository) {
        this.hospitalRepository = hospitalRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.patientRepository = patientRepository;
        this.admissionRepository = admissionRepository;
        this.userRepository = userRepository;
        this.medicalExpenseRepository = medicalExpenseRepository;
        this.courierRepository = courierRepository;
        this.transitMissionRepository = transitMissionRepository;
        this.auditLedgerRepository = auditLedgerRepository;
        this.matchNotificationRepository = matchNotificationRepository;
        this.recipientRequestRepository = recipientRequestRepository;
        this.allocationService = allocationService;
        this.doctorRepository = doctorRepository;
        this.bedRepository = bedRepository;
        this.wardRepository = wardRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.prescriptionItemRepository = prescriptionItemRepository;
        this.medicineRepository = medicineRepository;
        this.labTestRequestRepository = labTestRequestRepository;
        this.labReportRepository = labReportRepository;
        this.appointmentRepository = appointmentRepository;
    }

    @GetMapping("/triage")
    public String showTriageDashboard(Model model, Authentication authentication) {
        model.addAttribute("hospitals", hospitalRepository.findAll());
        model.addAttribute("blankPatient", new Patient());
        addAdmissionFormContext(model, authentication);
        return "triage";
    }

    private void addAdmissionFormContext(Model model, Authentication authentication) {
        Long hospitalId = userRepository.findByUsername(authentication.getName())
            .map(User::getHospitalId).orElse(null);
        if (hospitalId == null) return;

        model.addAttribute("hospitalDoctors", doctorRepository.findByHospitalId(hospitalId));

        List<Long> wardIds = wardRepository.findByHospitalId(hospitalId).stream().map(Ward::getId).toList();
        model.addAttribute("availableBeds",
            wardIds.isEmpty() ? List.of() : bedRepository.findByWardIdInAndStatus(wardIds, "AVAILABLE"));
    }

    @GetMapping("/triage/admitted-patients")
    public String showAdmittedPatients(Model model) {
        List<Admission> activeAdmissions = admissionRepository.findByDischargeDateIsNull();

        List<java.util.Map<String, Object>> rows = new ArrayList<>();
        for (Admission admission : activeAdmissions) {
            java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("admission", admission);
            row.put("patientName", null);
            row.put("phoneNumber", null);
            row.put("hospitalName", null);
            row.put("wardName", null);
            row.put("bedLabel", null);

            patientRepository.findById(admission.getPatientId()).ifPresent(p -> {
                row.put("patientName", p.getName());
                row.put("phoneNumber", p.getPhoneNumber());
            });
            hospitalRepository.findById(admission.getHospitalId()).ifPresent(h -> row.put("hospitalName", h.getName()));

            if (admission.getBedId() != null) {
                bedRepository.findById(admission.getBedId()).ifPresent(bed -> {
                    row.put("bedLabel", bed.getBedLabel());
                    wardRepository.findById(bed.getWardId()).ifPresent(w -> row.put("wardName", w.getWardName()));
                });
            }

            rows.add(row);
        }

        model.addAttribute("admittedRows", rows);
        return "admitted-patients";
    }

    @GetMapping("/triage/monthly-logistics")
    public String showMonthlyLogistics(@RequestParam(value = "year", required = false) Integer year,
                                        @RequestParam(value = "month", required = false) Integer month,
                                        Model model) {
        if (year == null || month == null) {
            java.time.LocalDate now = java.time.LocalDate.now();
            year = now.getYear();
            month = now.getMonthValue();
        }

        java.time.LocalDateTime rangeStart = java.time.LocalDateTime.of(year, month, 1, 0, 0);
        java.time.LocalDateTime rangeEnd = rangeStart.plusMonths(1);

        List<Admission> allAdmissions = admissionRepository.findAll();
        List<java.util.Map<String, Object>> rows = new ArrayList<>();
        for (Admission admission : allAdmissions) {
            if (admission.getAdmissionDate() == null) continue;
            boolean inRange = !admission.getAdmissionDate().isBefore(rangeStart) && admission.getAdmissionDate().isBefore(rangeEnd);
            if (!inRange) continue;

            java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("admission", admission);
            row.put("patientName", null);
            row.put("hospitalName", null);
            row.put("wardName", null);
            row.put("bedLabel", null);

            patientRepository.findById(admission.getPatientId()).ifPresent(p -> row.put("patientName", p.getName()));
            hospitalRepository.findById(admission.getHospitalId()).ifPresent(h -> row.put("hospitalName", h.getName()));
            if (admission.getBedId() != null) {
                bedRepository.findById(admission.getBedId()).ifPresent(bed -> {
                    row.put("bedLabel", bed.getBedLabel());
                    wardRepository.findById(bed.getWardId()).ifPresent(w -> row.put("wardName", w.getWardName()));
                });
            }
            rows.add(row);
        }

        model.addAttribute("logisticsRows", rows);
        model.addAttribute("selectedYear", year);
        model.addAttribute("selectedMonth", month);
        return "monthly-logistics";
    }

    /**
     * Phone number is the reliable identifier here — two patients can
     * share a name, but matching on name OR phone means staff can search
     * with whichever detail they have on hand (someone calling in with
     * just a name, or pulling a chart with just a phone number on file).
     */
    private List<PatientSummary> buildPatientSummaries(String query) {
        List<Patient> matches = query.trim().isEmpty()
            ? List.of()
            : patientRepository.searchByNameOrPhone(query.trim());

        List<PatientSummary> summaries = new ArrayList<>();
        for (Patient patient : matches) {
            long totalStays = admissionRepository.countByPatientId(patient.getId());
            summaries.add(new PatientSummary(
                patient.getId(), patient.getName(), patient.getPhoneNumber(),
                patient.getBloodType(), patient.getHlaMarkers(), totalStays
            ));
        }
        return summaries;
    }

    @GetMapping("/triage/search")
    public String searchPatients(@RequestParam("query") String query, Model model, Authentication authentication) {

        model.addAttribute("hospitals", hospitalRepository.findAll());
        model.addAttribute("blankPatient", new Patient());
        model.addAttribute("searchQuery", query);
        model.addAttribute("patientSummaries", buildPatientSummaries(query));
        addAdmissionFormContext(model, authentication);

        return "triage";
    }

    @GetMapping("/surgeon/patient-search")
    public String searchPatientsForSurgeon(@RequestParam("query") String query, Model model) {
        model.addAttribute("searchQuery", query);
        model.addAttribute("patientSummaries", buildPatientSummaries(query));
        return "patient-search-fragment";
    }

    /**
     * JSON patient search — returns a flat list of matching patients so
     * the register-recipient page can populate its selector without
     * parsing HTML fragments (which caused the 500 errors previously).
     */
    @GetMapping("/surgeon/patient-search-json")
    @ResponseBody
    public java.util.List<java.util.Map<String, Object>> searchPatientsJson(
            @RequestParam("query") String query) {
        java.util.List<java.util.Map<String, Object>> results = new java.util.ArrayList<>();
        if (query == null || query.isBlank()) return results;
        String q = query.toLowerCase().trim();
        for (Patient p : patientRepository.findAll()) {
            boolean nameMatch   = p.getName()        != null && p.getName().toLowerCase().contains(q);
            boolean phoneMatch  = p.getPhoneNumber() != null && p.getPhoneNumber().contains(q);
            if (nameMatch || phoneMatch) {
                java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
                row.put("patientId",   p.getId());
                row.put("name",        p.getName());
                row.put("phoneNumber", p.getPhoneNumber());
                row.put("bloodType",   p.getBloodType());
                results.add(row);
            }
        }
        return results;
    }

    /** Dedicated page: register a recipient need (replaces inline form). */
    @GetMapping("/surgeon/register-recipient")
    public String showRegisterRecipient(@RequestParam(value = "justAdded", required = false) String justAdded,
                                         Model model, Authentication authentication) {
        model.addAttribute("hospitals", hospitalRepository.findAll());
        model.addAttribute("justAdded", justAdded);
        try {
            model.addAttribute("openRecipientRequests", recipientRequestRepository.findByStatus("WAITING"));
        } catch (Exception ex) { /* table may not exist yet */ }
        try {
            userRepository.findByUsername(authentication.getName())
                .map(User::getHospitalId)
                .filter(hid -> hid != null)
                .ifPresent(hid -> model.addAttribute("myHospitalNotifications",
                    matchNotificationRepository.findByHospitalIdAndStatusOrderByCreatedAtDesc(hid, "PENDING")));
        } catch (Exception ex) { /* ignore */ }
        return "register-recipient";
    }

    /** Dedicated page: register a new specimen (replaces inline form). */
    @GetMapping("/surgeon/register-specimen")
    public String showRegisterSpecimen(Model model, Authentication authentication) {
        model.addAttribute("blankSpecimen", new InventoryItem());
        model.addAttribute("hospitals", hospitalRepository.findAll());
        try {
            userRepository.findByUsername(authentication.getName())
                .map(User::getHospitalId)
                .filter(hid -> hid != null)
                .ifPresent(hid -> model.addAttribute("myHospitalNotifications",
                    matchNotificationRepository.findByHospitalIdAndStatusOrderByCreatedAtDesc(hid, "PENDING")));
        } catch (Exception ex) { /* ignore */ }
        return "register-specimen";
    }


    /**
     * One admission form replaces what used to be two separate paths
     * ("Admit New Patient" and the "Emergency Intake" modal) — both wrote
     * to the same Patient/Admission tables anyway, so the duplication
     * just meant two ways to end up in the same place. Billing now starts
     * empty: the first charge gets logged from the patient detail page
     * once the admission already exists, since real hospitals add charges
     * across a stay rather than all up front at intake. Phone number is
     * now required at intake, since it's what makes the patient findable
     * again later without scrolling a list.
     */
    @PostMapping("/admit-patient")
    @Transactional
    public String processAdmission(@ModelAttribute Patient patient,
                                    @RequestParam(value = "doctorId", required = false) Long doctorId,
                                    @RequestParam(value = "bedId", required = false) Long bedId,
                                    @RequestParam("diagnosisNotes") String diagnosisNotes,
                                    Authentication authentication) {

        Long hospitalId = userRepository.findByUsername(authentication.getName())
            .map(User::getHospitalId)
            .orElse(null);

        if (hospitalId == null) {
            throw new IllegalArgumentException("No hospital assigned to logged-in triage user: " + authentication.getName());
        }

        Patient savedPatient = patientRepository.save(patient);
        Admission newAdmission = new Admission(savedPatient.getId(), hospitalId, diagnosisNotes);
        newAdmission.setDoctorId(doctorId);
        newAdmission.setBedId(bedId);
        Admission savedAdmission = admissionRepository.save(newAdmission);

        if (bedId != null) {
            bedRepository.findById(bedId).ifPresent(bed -> {
                bed.setStatus("OCCUPIED");
                bedRepository.save(bed);
            });
        }

        // Doctor consultation fee is charged the moment a doctor is picked at
        // intake — this is the general-admission consult charge, logged
        // straight onto the new stay so it shows up at the Billing Counter
        // without anyone re-typing it later.
        if (doctorId != null) {
            doctorRepository.findById(doctorId).ifPresent(doctor -> {
                MedicalExpense consultFee = new MedicalExpense(
                    savedAdmission.getId(),
                    "Doctor Consultation Fee (" + doctor.getSpecialization() + ")",
                    "CONSULTATION",
                    doctor.getConsultationFee()
                );
                medicalExpenseRepository.save(consultFee);
            });
        }

        return "redirect:/triage/patient/" + savedPatient.getId();
    }







    @PostMapping("/discharge-admission/{id}")
    @Transactional
    public String dischargeAdmission(@PathVariable("id") Long admissionId) {
        Long patientId = admissionRepository.findById(admissionId).map(admission -> {
            admission.setDischargeDate(LocalDateTime.now());
            admissionRepository.save(admission);

            if (admission.getBedId() != null) {
                bedRepository.findById(admission.getBedId()).ifPresent(bed -> {
                    bed.setStatus("AVAILABLE");
                    bedRepository.save(bed);
                });
            }

            return admission.getPatientId();
        }).orElse(null);

        return patientId != null ? "redirect:/triage/patient/" + patientId : "redirect:/triage";
    }

    /**
     * Covers the "consulted, then decided to admit" gap — a patient who
     * came in for an outpatient consult (e.g. doctor scan found kidney
     * stones) and now needs a bed, after the original triage registration
     * already happened without one. Also lets staff move a patient who
     * already has a bed to a different one. Old bed (if any) is freed
     * back to AVAILABLE before the new one is marked OCCUPIED.
     */
    @PostMapping("/assign-bed")
    @Transactional
    public String assignBedToActiveAdmission(@RequestParam("patientId") Long patientId,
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

        return "redirect:/triage/patient/" + patientId;
    }

    /**
     * Patient detail / readmission history page — replaces the old flat,
     * ever-growing admission feed. Shows every visit this patient has ever
     * had (discharged and active), each with its own expense ledger and
     * total, instead of one undifferentiated scrolling list.
     */
    /**
     * Full Patient Profile — Medical History (past diagnoses across every
     * admission), Current Treatments (active prescriptions + open lab
     * requests), Reports (completed lab results), Prescriptions (full
     * history), and Admissions (the stay-by-stay ledger this page already
     * had). Billing total is shown read-only here — Receptionist can see
     * what's owed but adding/editing charges now lives only at the
     * billing counter, which is the only place that's allowed to.
     */
    @GetMapping("/triage/patient/{patientId}")
    public String showPatientDetail(@PathVariable("patientId") Long patientId, Model model) {
        Patient patient = patientRepository.findById(patientId)
            .orElseThrow(() -> new IllegalArgumentException("Unknown patient: " + patientId));

        List<Admission> admissions = admissionRepository.findByPatientIdOrderByAdmissionDateDesc(patientId);
        List<AdmissionDetail> details = new ArrayList<>();
        for (Admission admission : admissions) {
            String hospitalName = hospitalRepository.findById(admission.getHospitalId())
                .map(Hospital::getName).orElse("Unknown Hospital");
            List<MedicalExpense> expenses = medicalExpenseRepository.findByAdmissionId(admission.getId());
            AdmissionDetail detail = new AdmissionDetail(admission, hospitalName, expenses);

            if (admission.getBedId() != null) {
                bedRepository.findById(admission.getBedId()).ifPresent(bed -> {
                    detail.setBedLabel(bed.getBedLabel());
                    wardRepository.findById(bed.getWardId()).ifPresent(w -> detail.setWardName(w.getWardName()));
                });
            } else if (admission.getDischargeDate() == null) {
                // Active stay with no bed yet — offer the assign-bed picker,
                // scoped to this admission's own hospital.
                List<Long> wardIds = wardRepository.findByHospitalId(admission.getHospitalId())
                    .stream().map(Ward::getId).toList();
                List<AdmissionDetail.BedOption> options = wardIds.isEmpty() ? List.of() :
                    bedRepository.findByWardIdInAndStatus(wardIds, "AVAILABLE").stream()
                        .map(bed -> {
                            String wardLabel = wardRepository.findById(bed.getWardId())
                                .map(Ward::getWardName).orElse("Ward");
                            return new AdmissionDetail.BedOption(bed.getId(), wardLabel + " — " + bed.getBedLabel());
                        }).toList();
                detail.setAvailableBedOptions(options);
            }

            details.add(detail);
        }
        model.addAttribute("patient", patient);
        model.addAttribute("admissionDetails", details);

        double totalUnpaid = details.stream()
            .flatMap(d -> d.getExpenses().stream())
            .filter(e -> "UNPAID".equals(e.getPaidStatus()))
            .mapToDouble(MedicalExpense::getAmount).sum();
        model.addAttribute("totalUnpaidAcrossStays", totalUnpaid);

        // Current Treatments: prescriptions not yet dispensed + lab tests not yet completed
        List<Prescription> allPrescriptions = prescriptionRepository.findByPatientIdOrderByPrescribedAtDesc(patientId);
        List<java.util.Map<String, Object>> prescriptionRows = allPrescriptions.stream().map(p -> {
            java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("prescription", p);
            row.put("doctorSpecialization", null);
            doctorRepository.findById(p.getDoctorId()).ifPresent(d -> row.put("doctorSpecialization", d.getSpecialization()));
            List<PrescriptionItem> items = prescriptionItemRepository.findByPrescriptionId(p.getId());
            List<java.util.Map<String, Object>> itemRows = items.stream().map(item -> {
                java.util.Map<String, Object> itemRow = new java.util.LinkedHashMap<>();
                itemRow.put("item", item);
                itemRow.put("medicineName", null);
                medicineRepository.findById(item.getMedicineId()).ifPresent(m -> itemRow.put("medicineName", m.getMedicineName()));
                return itemRow;
            }).toList();
            row.put("items", itemRows);
            return row;
        }).toList();
        model.addAttribute("prescriptionRows", prescriptionRows);

        List<LabTestRequest> allLabRequests = labTestRequestRepository.findByPatientIdOrderByRequestedAtDesc(patientId);
        List<java.util.Map<String, Object>> labRows = allLabRequests.stream().map(req -> {
            java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("request", req);
            row.put("report", null);
            labReportRepository.findByTestRequestId(req.getId()).ifPresent(rep -> row.put("report", rep));
            return row;
        }).toList();
        model.addAttribute("labRows", labRows);

        model.addAttribute("appointments", appointmentRepository.findByPatientIdOrderByAppointmentDateDesc(patientId));

        return "patient-detail";
    }

    // (Manual charge-logging by Receptionist removed — every charge now
    // originates automatically at its source: Pharmacy on dispense, Lab on
    // test request, Doctor on consultation booking, and Billing for the
    // computed per-day room charge. Receptionist's patient profile page is
    // now read-only for billing, matching how a real front desk works.)

    // =========================================================
    // 🏨 HOSPITAL NETWORK MANAGEMENT (ADMIN)
    // =========================================================

    @GetMapping("/admin/hospitals")
    public String showHospitalManagement(Model model) {
        model.addAttribute("hospitals", hospitalRepository.findAll());
        model.addAttribute("blankHospital", new Hospital());
        return "hospital-admin";
    }

    @PostMapping("/admin/hospitals/add")
    public String addHospital(@ModelAttribute Hospital hospital) {
        hospitalRepository.save(hospital);
        return "redirect:/admin/hospitals";
    }

    // =========================================================
    // 🔬 SURGEON DASHBOARD: DYNAMIC ALLOCATION ALGORITHM + SPECIMEN INTAKE
    // =========================================================

    @GetMapping("/surgeon")
    public String showSurgeonDashboard(Model model, Authentication authentication) {
        model.addAttribute("availableSpecimens", inventoryItemRepository.findByStatusBadge("AVAILABLE"));
        model.addAttribute("reservedSpecimens", inventoryItemRepository.findByStatusBadge("RESERVED"));
        model.addAttribute("hospitals", hospitalRepository.findAll());
        model.addAttribute("blankSpecimen", new InventoryItem());
        model.addAttribute("blankRecipientRequest", new RecipientRequest());
        model.addAttribute("allPatients", patientRepository.findAll());

        // Defensive: if match_notifications hasn't been created yet (e.g. the
        // schema script wasn't re-run after this feature was added), this
        // page should still render rather than 500 the whole dashboard.
        try {
            userRepository.findByUsername(authentication.getName())
                .map(User::getHospitalId)
                .filter(hospitalId -> hospitalId != null)
                .ifPresent(hospitalId -> model.addAttribute("myHospitalNotifications",
                    matchNotificationRepository.findByHospitalIdAndStatusOrderByCreatedAtDesc(hospitalId, "PENDING")));
        } catch (Exception ex) {
            model.addAttribute("notificationLoadError",
                "Match notifications unavailable — run the latest sql/lifeline_full_schema.sql against your database.");
        }

        try {
            model.addAttribute("openRecipientRequests", recipientRequestRepository.findByStatus("WAITING"));
        } catch (Exception ex) {
            model.addAttribute("recipientRequestLoadError",
                "Recipient waitlist unavailable — run the latest sql/lifeline_full_schema.sql against your database.");
        }

        return "surgeon";
    }

    /**
     * Specimen intake: this is how an organ or blood unit actually enters
     * the network — a surgeon or hospital staff member at the originating
     * hospital logs it here the moment it becomes available (donor
     * referral, surplus blood draw, etc). Before this endpoint existed,
     * nothing could ever appear in inventory_items except by hand in SQL.
     *
     * Registering immediately scores the specimen against every active
     * admission network-wide and fans out MatchNotification rows plus a
     * live WebSocket alert for the best match — visible to every connected
     * hospital, not just the one that logged it.
     */
    @PostMapping("/surgeon/register-specimen")
    public String registerSpecimen(@ModelAttribute InventoryItem specimen,
                                    @RequestParam("originHospitalId") Long originHospitalId,
                                    Authentication authentication,
                                    RedirectAttributes redirectAttributes) {
        specimen.setOriginHospitalId(originHospitalId);
        specimen.setStatusBadge("AVAILABLE");

        userRepository.findByUsername(authentication.getName())
            .ifPresent(user -> specimen.setRegisteredByUserId(user.getId()));

        InventoryItem saved = allocationService.registerSpecimenAndNotify(specimen);
        redirectAttributes.addFlashAttribute("justRegisteredItemId", saved.getId());
        return "redirect:/surgeon/register-specimen";
    }

    /**
     * The other half of specimen intake: registering a patient's standing
     * need ("this patient needs a kidney, blood type B+") independent of
     * whether they currently have an active admission — the actual
     * transplant-waitlist model. A patient registered here gets scored
     * against every future specimen registration the same way an active
     * admission would be, until the request is fulfilled or cancelled.
     */
    @PostMapping("/surgeon/register-recipient-request")
    public String registerRecipientRequest(@RequestParam("patientId") Long patientId,
                                            @RequestParam("hospitalId") Long hospitalId,
                                            @RequestParam("neededType") String neededType,
                                            @RequestParam("neededSpecimenName") String neededSpecimenName,
                                            @RequestParam(value = "urgencyScore", required = false) Integer urgencyScore) {
        // If the form doesn't send urgencyScore for any reason (template/input mismatch),
        // default to a safe value so registration still works instead of 500'ing.
        int safeUrgencyScore = urgencyScore != null ? urgencyScore : 50;

        RecipientRequest request = new RecipientRequest(
            patientId, hospitalId, neededType, neededSpecimenName, safeUrgencyScore, "WAITING"
        );
        recipientRequestRepository.save(request);


        // Order-sensitivity fix:
        // After a WAITING recipient request is created, if there are already
        // compatible AVAILABLE specimens in the network, create
        // match_notifications + broadcast live match alerts immediately.
        List<InventoryItem> availableItems = inventoryItemRepository.findByStatusBadge("AVAILABLE");
        for (InventoryItem item : availableItems) {
            if (item == null) continue;
            if (item.getType() == null) continue;
            if (!item.getType().equalsIgnoreCase(request.getNeededType())) continue;
            if (item.getSpecimenName() == null) continue;
            if (!item.getSpecimenName().equalsIgnoreCase(request.getNeededSpecimenName())) continue;

            allocationService.registerSpecimenAndNotify(item);
        }

        return "redirect:/surgeon/register-recipient?justAdded=1";
    }


    @PostMapping("/surgeon/cancel-recipient-request/{id}")
    public String cancelRecipientRequest(@PathVariable("id") Long requestId) {
        recipientRequestRepository.findById(requestId).ifPresent(request -> {
            if ("WAITING".equals(request.getStatus())) {
                request.setStatus("CANCELLED");
                recipientRequestRepository.save(request);
            }
        });
        return "redirect:/surgeon/register-recipient";
    }

    @GetMapping("/surgeon/preview-ranking/{itemId}")
    public String previewRanking(@PathVariable("itemId") Long itemId, Model model) {
        List<RecipientCandidate> ranked = allocationService.previewRanking(itemId);
        model.addAttribute("availableSpecimens", inventoryItemRepository.findByStatusBadge("AVAILABLE"));
        model.addAttribute("reservedSpecimens", inventoryItemRepository.findByStatusBadge("RESERVED"));
        model.addAttribute("hospitals", hospitalRepository.findAll());
        model.addAttribute("blankSpecimen", new InventoryItem());
        model.addAttribute("blankRecipientRequest", new RecipientRequest());
        model.addAttribute("allPatients", patientRepository.findAll());
        model.addAttribute("rankedCandidates", ranked);
        model.addAttribute("previewedItemId", itemId);
        return "surgeon";
    }

    @PostMapping("/match-patient/{itemId}")
    public String triggerAllocation(@PathVariable("itemId") Long itemId, RedirectAttributes redirectAttributes) {
        Optional<RecipientCandidate> winner = allocationService.allocateBestMatch(itemId);
        winner.ifPresent(w -> redirectAttributes.addFlashAttribute("lastAllocationResult", w));
        return "redirect:/surgeon";
    }

    // =========================================================
    // 📡 DISPATCHER DASHBOARD: INVENTORY + AUDIT LEDGER
    // =========================================================

    @GetMapping("/dispatcher")
    public String showDispatcherDashboard(Model model) {
        model.addAttribute("activeAdmissions", admissionRepository.findByDischargeDateIsNull());
        model.addAttribute("criticalAssets", inventoryItemRepository.findAll());
        try {
            model.addAttribute("auditTrail", auditLedgerRepository.findTop20ByOrderByTimestampDesc());
        } catch (Exception ex) {
            // If the schema wasn't refreshed correctly and audit_ledger doesn't exist yet,
            // keep the rest of the dispatcher page working.
            model.addAttribute("auditLoadError",
                "audit_ledger table missing — run sql/lifeline_full_schema.sql to recreate schema/trigger.");
        }

        model.addAttribute("idleCouriers", courierRepository.findByCurrentStatus("IDLE"));
        model.addAttribute("allCouriers", courierRepository.findAll());

        try {
            model.addAttribute("pendingNotifications", matchNotificationRepository.findAll().stream()
                .filter(n -> "PENDING".equals(n.getStatus())).toList());
        } catch (Exception ex) {
            model.addAttribute("notificationLoadError",
                "Match notifications unavailable — run the latest sql/lifeline_full_schema.sql against your database.");
        }

        return "dispatcher";
    }

    @PostMapping("/dispatch-mission")
    @Transactional
    public String dispatchMission(@RequestParam("itemId") Long itemId,
                                   @RequestParam("courierId") Long courierId) {

        inventoryItemRepository.findById(itemId).ifPresent(item -> {
            // Optimistic locking guard: re-read inside the transaction so the
            // @Version check fires against the latest row if another
            // dispatcher beat us to assigning this same specimen.
            item.setStatusBadge("IN_TRANSIT");
            inventoryItemRepository.save(item);
        });

        courierRepository.findById(courierId).ifPresent(courier -> {
            courier.setCurrentStatus("ASSIGNED");
            courierRepository.save(courier);
        });

        TransitMission mission = new TransitMission(itemId, courierId, "EN_ROUTE");
        transitMissionRepository.save(mission);

        return "redirect:/dispatcher";
    }

    // =========================================================
    // 🚑 COURIER DASHBOARD: TRANSIT MISSIONS
    // =========================================================

    @GetMapping("/courier")
    public String showCourierDashboard(Model model, Authentication authentication) {
        // Previously this showed every EN_ROUTE/PREPARING mission network-wide,
        // regardless of which courier was logged in — meaning any courier saw
        // (and could mark delivered) every other courier's runs too. Scope it
        // to the courier record tied to this user's account instead.
        Optional<User> currentUser = userRepository.findByUsername(authentication.getName());
        Optional<Courier> myCourier = currentUser.flatMap(u -> courierRepository.findByUserId(u.getId()));

        if (myCourier.isPresent()) {
            Long courierId = myCourier.get().getId();
            model.addAttribute("myCourier", myCourier.get());
            model.addAttribute("activeMissions", transitMissionRepository.findByMissionStatus("EN_ROUTE")
                .stream().filter(m -> courierId.equals(m.getCourierId())).toList());
            model.addAttribute("preparingMissions", transitMissionRepository.findByMissionStatus("PREPARING")
                .stream().filter(m -> courierId.equals(m.getCourierId())).toList());
        } else {
            // Account has no linked couriers row (e.g. seeded admin browsing this
            // page) — fall back to showing everything rather than a hard error.
            model.addAttribute("activeMissions", transitMissionRepository.findByMissionStatus("EN_ROUTE"));
            model.addAttribute("preparingMissions", transitMissionRepository.findByMissionStatus("PREPARING"));
        }
        return "courier";
    }

    @PostMapping("/complete-mission/{missionId}")
    @Transactional
    public String completeMission(@PathVariable("missionId") Long missionId) {
        transitMissionRepository.findById(missionId).ifPresent(mission -> {
            mission.setMissionStatus("DELIVERED");
            transitMissionRepository.save(mission);

            inventoryItemRepository.findById(mission.getItemId()).ifPresent(item -> {
                item.setStatusBadge("CONSUMED");
                inventoryItemRepository.save(item);
            });

            courierRepository.findById(mission.getCourierId()).ifPresent(courier -> {
                courier.setCurrentStatus("IDLE");
                courierRepository.save(courier);
            });
        });

        return "redirect:/courier";
    }
}
