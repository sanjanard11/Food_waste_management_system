package com.foodwaste.foodwaste.repository;

import com.foodwaste.foodwaste.model.DeliveryLocationLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DeliveryLocationLogRepository extends JpaRepository<DeliveryLocationLog, Long> {

    List<DeliveryLocationLog> findTop20ByDeliveryIdOrderByRecordedAtDesc(Long deliveryId);
}
