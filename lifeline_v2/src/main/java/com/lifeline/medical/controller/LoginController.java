package com.lifeline.medical.controller;

import com.lifeline.medical.model.Courier;
import com.lifeline.medical.model.Doctor;
import com.lifeline.medical.model.User;
import com.lifeline.medical.repository.CourierRepository;
import com.lifeline.medical.repository.DoctorRepository;
import com.lifeline.medical.repository.HospitalRepository;
import com.lifeline.medical.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class LoginController {

    private final UserRepository userRepository;
    private final HospitalRepository hospitalRepository;
    private final CourierRepository courierRepository;
    private final DoctorRepository doctorRepository;
    private final PasswordEncoder passwordEncoder;

    public LoginController(UserRepository userRepository,
                            HospitalRepository hospitalRepository,
                            CourierRepository courierRepository,
                            DoctorRepository doctorRepository,
                            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.hospitalRepository = hospitalRepository;
        this.courierRepository = courierRepository;
        this.doctorRepository = doctorRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping("/")
    public String showLandingPage(Model model) {
        model.addAttribute("hospitals", hospitalRepository.findAll());
        return "index";
    }

    @GetMapping("/login")
    public String showLoginForm() {
        return "login";
    }

    @GetMapping("/register")
    public String showRegistrationForm(Model model) {
        model.addAttribute("newUser", new User());
        model.addAttribute("hospitals", hospitalRepository.findAll());
        return "register";
    }

    @PostMapping("/register")
    public String processRegistration(@ModelAttribute User user,
                                       @RequestParam(value = "hospitalId", required = false) Long hospitalId,
                                       @RequestParam(value = "transportType", required = false) String transportType,
                                       @RequestParam(value = "courierPhone", required = false) String courierPhone,
                                       @RequestParam(value = "specialization", required = false) String specialization,
                                       @RequestParam(value = "experienceYears", required = false) Integer experienceYears,
                                       @RequestParam(value = "consultationFee", required = false) Double consultationFee) {
        user.setPassword(passwordEncoder.encode(user.getPassword()));

        boolean isNetworkWideRole = "DISPATCHER".equals(user.getRole()) || "COURIER".equals(user.getRole());
        user.setHospitalId(isNetworkWideRole ? null : hospitalId);

        User savedUser = userRepository.save(user);

        if ("COURIER".equals(user.getRole())) {
            Courier courier = new Courier();
            courier.setUserId(savedUser.getId());
            courier.setTransportType(transportType != null && !transportType.isBlank() ? transportType : "AMBULANCE");
            courier.setCurrentStatus("IDLE");
            courier.setPhoneNumber(courierPhone != null && !courierPhone.isBlank() ? courierPhone : "N/A");
            courierRepository.save(courier);
        }

        if ("DOCTOR".equals(user.getRole()) && hospitalId != null) {
            Doctor doctor = new Doctor();
            doctor.setUserId(savedUser.getId());
            doctor.setHospitalId(hospitalId);
            doctor.setSpecialization(specialization != null && !specialization.isBlank() ? specialization : "General Medicine");
            doctor.setExperienceYears(experienceYears != null ? experienceYears : 0);
            doctor.setConsultationFee(consultationFee != null ? consultationFee : 500.00);
            doctorRepository.save(doctor);
        }

        return "redirect:/register?success=true";
    }
}
