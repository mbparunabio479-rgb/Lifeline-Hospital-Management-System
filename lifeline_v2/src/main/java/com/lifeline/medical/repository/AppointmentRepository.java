package com.lifeline.medical.repository;

import com.lifeline.medical.model.Appointment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {
    List<Appointment> findByStatus(String status);
    List<Appointment> findByDoctorIdOrderByAppointmentDateAscAppointmentTimeAsc(Long doctorId);
    List<Appointment> findByPatientIdOrderByAppointmentDateDesc(Long patientId);

    // Dashboard's "Today's Appointments" count
    long countByAppointmentDate(java.time.LocalDate date);
}
