package com.lifeline.medical.service;

import com.lifeline.medical.engine.AllocationEngine;
import com.lifeline.medical.engine.RecipientCandidate;
import com.lifeline.medical.model.Admission;
import com.lifeline.medical.model.Hospital;
import com.lifeline.medical.model.InventoryItem;
import com.lifeline.medical.model.MatchNotification;
import com.lifeline.medical.model.Patient;
import com.lifeline.medical.model.RecipientRequest;
import com.lifeline.medical.repository.AdmissionRepository;
import com.lifeline.medical.repository.HospitalRepository;
import com.lifeline.medical.repository.InventoryItemRepository;
import com.lifeline.medical.repository.MatchNotificationRepository;
import com.lifeline.medical.repository.PatientRepository;
import com.lifeline.medical.repository.RecipientRequestRepository;
import com.lifeline.medical.websocket.MatchAlertSocketHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class AllocationService {

    private final InventoryItemRepository inventoryItemRepository;
    private final AdmissionRepository admissionRepository;
    private final PatientRepository patientRepository;
    private final HospitalRepository hospitalRepository;
    private final MatchNotificationRepository matchNotificationRepository;
    private final RecipientRequestRepository recipientRequestRepository;
    private final MatchAlertSocketHandler matchAlertSocketHandler;
    private final AllocationEngine allocationEngine = new AllocationEngine();

    public AllocationService(InventoryItemRepository inventoryItemRepository,
                              AdmissionRepository admissionRepository,
                              PatientRepository patientRepository,
                              HospitalRepository hospitalRepository,
                              MatchNotificationRepository matchNotificationRepository,
                              RecipientRequestRepository recipientRequestRepository,
                              MatchAlertSocketHandler matchAlertSocketHandler) {
        this.inventoryItemRepository = inventoryItemRepository;
        this.admissionRepository = admissionRepository;
        this.patientRepository = patientRepository;
        this.hospitalRepository = hospitalRepository;
        this.matchNotificationRepository = matchNotificationRepository;
        this.recipientRequestRepository = recipientRequestRepository;
        this.matchAlertSocketHandler = matchAlertSocketHandler;
    }

    @Transactional(readOnly = true)
    public List<RecipientCandidate> previewRanking(Long itemId) {
        InventoryItem item = inventoryItemRepository.findById(itemId)
            .orElseThrow(() -> new IllegalArgumentException("Unknown inventory item: " + itemId));

        Hospital originHospital = hospitalRepository.findById(item.getOriginHospitalId())
            .orElseThrow(() -> new IllegalStateException("Origin hospital missing for item " + itemId));

        List<RecipientCandidate> candidates = buildCandidates(item, originHospital);
        return allocationEngine.rankCandidates(candidates);
    }

    @Transactional(isolation = Isolation.SERIALIZABLE)
    public Optional<RecipientCandidate> allocateBestMatch(Long itemId) {
        // Pessimistic row lock: blocks any other transaction trying to
        // read/allocate this same specimen until we commit or roll back.
        InventoryItem item = inventoryItemRepository.findByIdForUpdate(itemId)
            .orElseThrow(() -> new IllegalArgumentException("Unknown inventory item: " + itemId));

        if (!"AVAILABLE".equalsIgnoreCase(item.getStatusBadge())) {
            // Already allocated by a transaction that beat us to the lock.
            return Optional.empty();
        }

        Hospital originHospital = hospitalRepository.findById(item.getOriginHospitalId())
            .orElseThrow(() -> new IllegalStateException("Origin hospital missing for item " + itemId));

        List<RecipientCandidate> candidates = buildCandidates(item, originHospital);

        if (candidates.isEmpty()) {
            return Optional.empty();
        }

        List<RecipientCandidate> ranked = allocationEngine.rankCandidates(candidates);
        RecipientCandidate winner = ranked.get(0);

        // Commit the allocation. The @Version bump on save() is the
        // optimistic-lock safety net underneath the pessimistic lock above.
        item.setStatusBadge("RESERVED");
        item.setAllocatedAdmissionId(winner.getAdmissionId()); // null when the winner came from the waitlist
        item.setAllocatedRecipientRequestId(winner.getRecipientRequestId()); // null when the winner came from an admission
        inventoryItemRepository.save(item);

        // If the winner came from the waitlist rather than an active
        // admission, mark that standing request fulfilled so it drops off
        // the open waitlist.
        if (winner.isFromWaitlist()) {
            recipientRequestRepository.findById(winner.getRecipientRequestId()).ifPresent(req -> {
                req.setStatus("FULFILLED");
                req.setFulfilledByItemId(item.getId());
                recipientRequestRepository.save(req);
            });
        }

        // Close out every pending notification for this specimen — once
        // it's allocated, the other notified hospitals' "claim" buttons
        // should stop being actionable.
        List<MatchNotification> pending = matchNotificationRepository.findByItemIdAndStatus(itemId, "PENDING");
        for (MatchNotification notification : pending) {
            boolean isWinningNotification = winner.isFromWaitlist()
                ? notification.getAdmissionId() == null && winner.getRecipientRequestId().equals(notification.getRecipientRequestId())
                : winner.getAdmissionId() != null && winner.getAdmissionId().equals(notification.getAdmissionId());
            notification.setStatus(isWinningNotification ? "CLAIMED" : "CLOSED");
            matchNotificationRepository.save(notification);
        }

        return Optional.of(winner);
    }

    /**
     * Registers a brand-new specimen as AVAILABLE, scores it against every
     * compatible candidate network-wide (active admissions + waitlist
     * requests), writes one MatchNotification row per compatible
     * candidate, and broadcasts a live alert for the single best match.
     */
    @Transactional
    public InventoryItem registerSpecimenAndNotify(InventoryItem newItem) {
        InventoryItem saved = inventoryItemRepository.save(newItem);

        Hospital originHospital = hospitalRepository.findById(saved.getOriginHospitalId())
            .orElseThrow(() -> new IllegalStateException("Origin hospital missing for item " + saved.getId()));

        List<RecipientCandidate> candidates = buildCandidates(saved, originHospital);

        if (candidates.isEmpty()) {
            return saved;
        }

        List<RecipientCandidate> ranked = allocationEngine.rankCandidates(candidates);

        for (RecipientCandidate candidate : ranked) {
            Long hospitalId = resolveCandidateHospitalId(candidate);
            if (hospitalId == null) continue;

            MatchNotification notification = new MatchNotification(
                saved.getId(), candidate.getAdmissionId(), candidate.getRecipientRequestId(),
                hospitalId, candidate.getPriorityScore(), "PENDING"
            );
            matchNotificationRepository.save(notification);
        }

        // Broadcast only the top match — that's the one worth interrupting
        // someone's dashboard for; the rest are still visible as
        // notification rows for whoever checks their queue.
        RecipientCandidate topMatch = ranked.get(0);
        Long topHospitalId = resolveCandidateHospitalId(topMatch);
        if (topHospitalId != null) {
            matchAlertSocketHandler.broadcastMatchAlert(new MatchAlertSocketHandler.MatchAlertFrame(
                saved.getId(), saved.getSpecimenName(), topMatch.getAdmissionId(), topMatch.getPatientName(),
                topHospitalId, topMatch.getPriorityScore(), System.currentTimeMillis()
            ));
        }

        return saved;
    }

    private Long resolveCandidateHospitalId(RecipientCandidate candidate) {
        if (candidate.isFromWaitlist()) {
            return recipientRequestRepository.findById(candidate.getRecipientRequestId())
                .map(RecipientRequest::getHospitalId).orElse(null);
        }
        return admissionRepository.findById(candidate.getAdmissionId())
            .map(Admission::getHospitalId).orElse(null);
    }

    private List<RecipientCandidate> buildCandidates(InventoryItem item, Hospital originHospital) {
        List<RecipientCandidate> candidates = new ArrayList<>();

        // Source 1: patients currently admitted for any reason. Triage no
        // longer assigns an urgency score (that input felt arbitrary coming
        // from an admissions desk), so every active-admission candidate
        // enters the ranking at a fixed baseline urgency. They still rank
        // purely on distance + tissue match against each other and against
        // waitlist candidates — the only way a patient gets a genuinely
        // elevated urgency score now is a surgeon explicitly registering
        // them on the recipient waitlist below, where urgency is a clinical
        // judgment a doctor is actually qualified to make.
        final int BASELINE_ADMISSION_URGENCY = 50;
        for (Admission admission : admissionRepository.findByDischargeDateIsNull()) {
            Optional<Patient> patientOpt = patientRepository.findById(admission.getPatientId());
            if (patientOpt.isEmpty()) continue;
            Patient patient = patientOpt.get();

            if (!bloodTypeCompatible(item.getBloodType(), patient.getBloodType())) continue;

            double distanceKm = distanceToHospital(originHospital, admission.getHospitalId());
            boolean tissueMatch = tissueMatches(item, patient);

            candidates.add(new RecipientCandidate(
                admission.getId(), patient.getId(), patient.getName(),
                BASELINE_ADMISSION_URGENCY, distanceKm, tissueMatch
            ));
        }

        // Source 2: patients on the standing waitlist for this kind of
        // specimen, whether or not they're currently admitted. Matched on
        // specimen type (ORGAN/BLOOD) and name (e.g. "Kidney") so a
        // request for a kidney doesn't get considered for a liver.
        for (RecipientRequest request : recipientRequestRepository.findByStatus("WAITING")) {
            if (!request.getNeededType().equalsIgnoreCase(item.getType())) continue;
            if (!request.getNeededSpecimenName().equalsIgnoreCase(item.getSpecimenName())) continue;

            Optional<Patient> patientOpt = patientRepository.findById(request.getPatientId());
            if (patientOpt.isEmpty()) continue;
            Patient patient = patientOpt.get();

            if (!bloodTypeCompatible(item.getBloodType(), patient.getBloodType())) continue;

            double distanceKm = distanceToHospital(originHospital, request.getHospitalId());
            boolean tissueMatch = tissueMatches(item, patient);

            candidates.add(RecipientCandidate.fromWaitlistRequest(
                request.getId(), patient.getId(), patient.getName(),
                request.getUrgencyScore(), distanceKm, tissueMatch
            ));
        }

        return candidates;
    }

    private double distanceToHospital(Hospital originHospital, Long destHospitalId) {
        return hospitalRepository.findById(destHospitalId)
            .map(dest -> AllocationEngine.haversineKm(
                originHospital.getLatitude(), originHospital.getLongitude(),
                dest.getLatitude(), dest.getLongitude()))
            .orElse(0.0);
    }

    private boolean tissueMatches(InventoryItem item, Patient patient) {
        return item.getHlaMarkers() != null && item.getHlaMarkers().equalsIgnoreCase(patient.getHlaMarkers());
    }

    /** Simplified ABO/Rh compatibility check (donor type compatible with recipient type). */
    private boolean bloodTypeCompatible(String donorType, String recipientType) {
        if (donorType == null || recipientType == null) return false;
        if (donorType.equalsIgnoreCase(recipientType)) return true;
        // O- is the universal donor for any recipient type
        return donorType.equalsIgnoreCase("O-");
    }
}
