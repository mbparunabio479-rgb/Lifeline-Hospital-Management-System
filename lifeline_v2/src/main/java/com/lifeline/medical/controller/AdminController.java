package com.lifeline.medical.controller;

import com.lifeline.medical.model.*;
import com.lifeline.medical.repository.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Controller
public class AdminController {

    private final UserRepository userRepository;
    private final HospitalRepository hospitalRepository;
    private final PatientRepository patientRepository;
    private final AdmissionRepository admissionRepository;
    private final BedRepository bedRepository;
    private final WardRepository wardRepository;
    private final AppointmentRepository appointmentRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final DoctorRepository doctorRepository;
    private final BillRepository billRepository;
    private final BillLineItemRepository billLineItemRepository;
    private final PaymentRepository paymentRepository;
    private final DoctorScheduleRepository doctorScheduleRepository;

    public AdminController(UserRepository userRepository,
                            HospitalRepository hospitalRepository,
                            PatientRepository patientRepository,
                            AdmissionRepository admissionRepository,
                            BedRepository bedRepository,
                            WardRepository wardRepository,
                            AppointmentRepository appointmentRepository,
                            InventoryItemRepository inventoryItemRepository,
                            DoctorRepository doctorRepository,
                            BillRepository billRepository,
                            BillLineItemRepository billLineItemRepository,
                            PaymentRepository paymentRepository,
                            DoctorScheduleRepository doctorScheduleRepository) {
        this.userRepository = userRepository;
        this.hospitalRepository = hospitalRepository;
        this.patientRepository = patientRepository;
        this.admissionRepository = admissionRepository;
        this.bedRepository = bedRepository;
        this.wardRepository = wardRepository;
        this.appointmentRepository = appointmentRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.doctorRepository = doctorRepository;
        this.billRepository = billRepository;
        this.billLineItemRepository = billLineItemRepository;
        this.paymentRepository = paymentRepository;
        this.doctorScheduleRepository = doctorScheduleRepository;
    }

    @GetMapping("/admin")
    public String showDashboard(Model model) {
        long totalPatients = patientRepository.count();
        long todaysAppointments = appointmentRepository.countByAppointmentDate(LocalDate.now());
        long totalBeds = bedRepository.count();
        long availableBeds = bedRepository.findByStatus("AVAILABLE").size();
        long bloodInventoryUnits = inventoryItemRepository.findByStatusBadge("AVAILABLE").size();
        long doctorsOnDuty = doctorRepository.count();

        model.addAttribute("totalPatients", totalPatients);
        model.addAttribute("todaysAppointments", todaysAppointments);
        model.addAttribute("totalBeds", totalBeds);
        model.addAttribute("availableBeds", availableBeds);
        model.addAttribute("bloodInventoryUnits", bloodInventoryUnits);
        model.addAttribute("doctorsOnDuty", doctorsOnDuty);
        model.addAttribute("hospitals", hospitalRepository.findAll());

        return "admin-dashboard";
    }

    @GetMapping("/admin/beds")
    public String showBedManagement(Model model) {
        List<Admission> activeAdmissions = admissionRepository.findByDischargeDateIsNull();
        java.util.Map<Long, Admission> admissionByBedId = new java.util.HashMap<>();
        for (Admission a : activeAdmissions) {
            if (a.getBedId() != null) admissionByBedId.put(a.getBedId(), a);
        }

        List<java.util.Map<String, Object>> wardRoster = new java.util.ArrayList<>();
        for (Hospital hospital : hospitalRepository.findAll()) {
            for (Ward ward : wardRepository.findByHospitalId(hospital.getId())) {
                List<Bed> beds = bedRepository.findByWardId(ward.getId());
                List<java.util.Map<String, Object>> bedRows = new java.util.ArrayList<>();
                for (Bed bed : beds) {
                    java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
                    row.put("bed", bed);
                    row.put("patientName", null);
                    row.put("patientId", null);
                    row.put("admissionId", null);
                    Admission occupant = admissionByBedId.get(bed.getId());
                    if (occupant != null) {
                        patientRepository.findById(occupant.getPatientId()).ifPresent(p -> {
                            row.put("patientName", p.getName());
                            row.put("patientId", p.getId());
                            row.put("admissionId", occupant.getId());
                        });
                    }
                    bedRows.add(row);
                }
                java.util.Map<String, Object> wardRow = new java.util.LinkedHashMap<>();
                wardRow.put("ward", ward);
                wardRow.put("hospitalName", hospital.getName());
                wardRow.put("beds", bedRows);
                wardRoster.add(wardRow);
            }
        }

        model.addAttribute("wardRoster", wardRoster);
        model.addAttribute("hospitals", hospitalRepository.findAll());
        model.addAttribute("totalBeds", bedRepository.count());
        model.addAttribute("availableBedCount", bedRepository.findByStatus("AVAILABLE").size());
        model.addAttribute("occupiedBedCount", bedRepository.findByStatus("OCCUPIED").size());
        model.addAttribute("maintenanceBedCount", bedRepository.findByStatus("MAINTENANCE").size());

        return "admin-beds";
    }

    @PostMapping("/admin/beds/add-ward")
    public String addWard(@org.springframework.web.bind.annotation.RequestParam("hospitalId") Long hospitalId,
                           @org.springframework.web.bind.annotation.RequestParam("wardName") String wardName,
                           @org.springframework.web.bind.annotation.RequestParam("wardType") String wardType) {
        Ward ward = new Ward();
        ward.setHospitalId(hospitalId);
        ward.setWardName(wardName);
        ward.setWardType(wardType);
        wardRepository.save(ward);
        return "redirect:/admin/beds";
    }

    /** Increases bed availability by adding a new bed to an existing ward. */
    @PostMapping("/admin/beds/add-bed")
    public String addBed(@org.springframework.web.bind.annotation.RequestParam("wardId") Long wardId,
                          @org.springframework.web.bind.annotation.RequestParam("bedLabel") String bedLabel) {
        Bed bed = new Bed();
        bed.setWardId(wardId);
        bed.setBedLabel(bedLabel);
        bed.setStatus("AVAILABLE");
        bedRepository.save(bed);
        return "redirect:/admin/beds";
    }

    @PostMapping("/admin/beds/{id}/delete")
    public String deleteBed(@PathVariable("id") Long bedId) {
        bedRepository.findById(bedId).ifPresent(bed -> {
            if ("AVAILABLE".equals(bed.getStatus())) {
                bedRepository.deleteById(bedId);
            }
        });
        return "redirect:/admin/beds";
    }

    @GetMapping("/admin/doctors")
    public String showDoctorSchedules(Model model) {
        List<Map<String, Object>> doctorRows = new java.util.ArrayList<>();
        for (Doctor doctor : doctorRepository.findAll()) {
            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("doctor", doctor);
            row.put("doctorName", userRepository.findById(doctor.getUserId())
                .map(User::getFullName).orElse("Unknown"));
            row.put("hospitalName", hospitalRepository.findById(doctor.getHospitalId())
                .map(Hospital::getName).orElse("Unknown"));

            List<DoctorSchedule> existing = doctorScheduleRepository.findByDoctorId(doctor.getId());
            Map<String, DoctorSchedule> existingByDay = new java.util.HashMap<>();
            for (DoctorSchedule s : existing) existingByDay.put(s.getDayOfWeek(), s);

            List<Map<String, Object>> weekRows = new java.util.ArrayList<>();
            for (String day : List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY")) {
                Map<String, Object> dayRow = new java.util.LinkedHashMap<>();
                dayRow.put("day", day);
                dayRow.put("existing", existingByDay.get(day));
                weekRows.add(dayRow);
            }
            row.put("weekRows", weekRows);
            doctorRows.add(row);
        }

        model.addAttribute("doctorRows", doctorRows);
        return "admin-doctors";
    }

    @PostMapping("/admin/doctors/{doctorId}/schedule/save")
    public String saveDoctorScheduleDay(@PathVariable("doctorId") Long doctorId,
                                         @RequestParam("dayOfWeek") String dayOfWeek,
                                         @RequestParam("startTime") String startTime,
                                         @RequestParam("endTime") String endTime) {
        DoctorSchedule slot = doctorScheduleRepository.findByDoctorIdAndDayOfWeek(doctorId, dayOfWeek)
            .orElseGet(DoctorSchedule::new);
        slot.setDoctorId(doctorId);
        slot.setDayOfWeek(dayOfWeek);
        slot.setStartTime(java.time.LocalTime.parse(startTime));
        slot.setEndTime(java.time.LocalTime.parse(endTime));
        doctorScheduleRepository.save(slot);
        return "redirect:/admin/doctors";
    }

    @PostMapping("/admin/doctors/schedule/{scheduleId}/delete")
    public String deleteDoctorScheduleDay(@PathVariable("scheduleId") Long scheduleId) {
        doctorScheduleRepository.deleteById(scheduleId);
        return "redirect:/admin/doctors";
    }

    @GetMapping("/admin/revenue")
    public String showMonthlyRevenue(@RequestParam(value = "year", required = false) Integer year,
                                      @RequestParam(value = "month", required = false) Integer month,
                                      Model model) {
        if (year == null || month == null) {
            LocalDate now = LocalDate.now();
            year = now.getYear();
            month = now.getMonthValue();
        }

        java.time.LocalDateTime rangeStart = java.time.LocalDateTime.of(year, month, 1, 0, 0);
        java.time.LocalDateTime rangeEnd = rangeStart.plusMonths(1);

        List<Payment> allPayments = paymentRepository.findAll();
        List<Payment> monthPayments = allPayments.stream()
            .filter(p -> p.getPaidAt() != null && !p.getPaidAt().isBefore(rangeStart) && p.getPaidAt().isBefore(rangeEnd))
            .toList();

        double totalRevenue = monthPayments.stream().mapToDouble(Payment::getAmountPaid).sum();

        java.util.Map<String, Double> revenueByCategory = new java.util.LinkedHashMap<>();
        for (Payment payment : monthPayments) {
            List<BillLineItem> items = billLineItemRepository.findByBillId(payment.getBillId());
            double billTotal = items.stream().mapToDouble(BillLineItem::getAmount).sum();
            if (billTotal <= 0) continue;
            for (BillLineItem item : items) {
                double share = payment.getAmountPaid() * (item.getAmount() / billTotal);
                revenueByCategory.merge(item.getCategory(), share, Double::sum);
            }
        }

        List<Map<String, Object>> paymentRows = monthPayments.stream().map(p -> {
            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("payment", p);
            row.put("patientName", null);
            billRepository.findById(p.getBillId()).ifPresent(bill ->
                patientRepository.findById(bill.getPatientId()).ifPresent(pt -> row.put("patientName", pt.getName())));
            return row;
        }).toList();

        model.addAttribute("selectedYear", year);
        model.addAttribute("selectedMonth", month);
        model.addAttribute("totalRevenue", totalRevenue);
        model.addAttribute("revenueByCategory", revenueByCategory);
        model.addAttribute("paymentRows", paymentRows);
        model.addAttribute("paymentCount", monthPayments.size());

        return "admin-revenue";
    }

    @GetMapping("/admin/users")
    public String showUserManagement(Model model) {
        model.addAttribute("allUsers", userRepository.findAll());
        model.addAttribute("hospitals", hospitalRepository.findAll());
        return "admin-users";
    }

    @PostMapping("/admin/users/delete/{id}")
    public String deleteUser(@PathVariable("id") Long userId) {
        userRepository.deleteById(userId);
        return "redirect:/admin/users";
    }

    @GetMapping("/admin/reports")
    public String showReports(Model model) {
        long dailyPatients = admissionRepository.findByDischargeDateIsNull().size();

        double monthlyRevenue = paymentRepository.findAll().stream()
            .mapToDouble(Payment::getAmountPaid).sum();

        long totalBeds = bedRepository.count();
        long occupiedBeds = bedRepository.findByStatus("OCCUPIED").size();
        double bedOccupancyPercent = totalBeds == 0 ? 0 : (occupiedBeds * 100.0 / totalBeds);

        long bloodUnitsConsumed = inventoryItemRepository.findAll().stream()
            .filter(i -> "BLOOD".equalsIgnoreCase(i.getType()) && "CONSUMED".equalsIgnoreCase(i.getStatusBadge()))
            .count();

        model.addAttribute("dailyPatients", dailyPatients);
        model.addAttribute("monthlyRevenue", monthlyRevenue);
        model.addAttribute("bedOccupancyPercent", Math.round(bedOccupancyPercent * 10.0) / 10.0);
        model.addAttribute("bloodUnitsConsumed", bloodUnitsConsumed);
        model.addAttribute("totalBills", billRepository.count());
        model.addAttribute("unpaidBills", billRepository.findByStatusNot("PAID").size());

        return "admin-reports";
    }
}
