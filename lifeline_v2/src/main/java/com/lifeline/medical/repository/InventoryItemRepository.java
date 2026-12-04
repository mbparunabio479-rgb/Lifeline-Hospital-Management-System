package com.lifeline.medical.repository;

import com.lifeline.medical.model.InventoryItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

public interface InventoryItemRepository extends JpaRepository<InventoryItem, Long> {

    List<InventoryItem> findByStatusBadge(String statusBadge);

    List<InventoryItem> findByStatusBadgeAndBloodType(String statusBadge, String bloodType);

    // PESSIMISTIC WRITE LOCK: row-level "SELECT ... FOR UPDATE" lock.
    // Used by the allocation engine so that while one transaction is busy
    // deciding whether to allocate this specimen, no other transaction can
    // even read it for the same purpose until the first commits/rolls back.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM InventoryItem i WHERE i.id = :id")
    Optional<InventoryItem> findByIdForUpdate(Long id);
}
