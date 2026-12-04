package com.lifeline.medical.repository;

import com.lifeline.medical.model.MatchNotification;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MatchNotificationRepository extends JpaRepository<MatchNotification, Long> {

    // Every still-open alert for a given hospital, newest first — this is
    // what a surgeon's dashboard polls to know "something just became
    // available that one of my patients is compatible with".
    List<MatchNotification> findByHospitalIdAndStatusOrderByCreatedAtDesc(Long hospitalId, String status);

    // Every notification fanned out for a single specimen, so we can close
    // out the rest the moment one of them gets claimed.
    List<MatchNotification> findByItemIdAndStatus(Long itemId, String status);
}
