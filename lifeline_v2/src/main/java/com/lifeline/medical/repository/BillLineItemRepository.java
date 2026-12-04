package com.lifeline.medical.repository;

import com.lifeline.medical.model.BillLineItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BillLineItemRepository extends JpaRepository<BillLineItem, Long> {
    List<BillLineItem> findByBillId(Long billId);
    List<BillLineItem> findByBillIdAndPaidStatus(Long billId, String paidStatus);
}
