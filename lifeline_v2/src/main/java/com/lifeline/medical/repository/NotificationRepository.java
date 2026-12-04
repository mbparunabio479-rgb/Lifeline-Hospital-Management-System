package com.lifeline.medical.repository;

import com.lifeline.medical.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findByUserIdAndIsReadFalseOrderByCreatedAtDesc(Long userId);
    List<Notification> findByHospitalIdAndIsReadFalseOrderByCreatedAtDesc(Long hospitalId);
}
