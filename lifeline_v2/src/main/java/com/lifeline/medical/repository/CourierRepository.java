package com.lifeline.medical.repository;

import com.lifeline.medical.model.Courier;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CourierRepository extends JpaRepository<Courier, Long> {

    List<Courier> findByCurrentStatus(String currentStatus);

    Optional<Courier> findByUserId(Long userId);
}
