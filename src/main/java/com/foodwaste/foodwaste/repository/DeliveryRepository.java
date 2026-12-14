package com.foodwaste.foodwaste.repository;

import com.foodwaste.foodwaste.model.Delivery;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DeliveryRepository extends JpaRepository<Delivery, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM Delivery d WHERE d.id = :id")
    Optional<Delivery> findByIdForUpdate(@Param("id") Long id);

    Optional<Delivery> findByFoodRequestId(Long foodRequestId);

    boolean existsByFoodRequestId(Long foodRequestId);

    List<Delivery> findByDonationId(Long donationId);

    List<Delivery> findByDonorEmailIgnoreCaseOrderByAssignedAtDesc(String donorEmail);

    List<Delivery> findByNgoIdOrderByAssignedAtDesc(Long ngoId);

    List<Delivery> findByNgoEmailIgnoreCaseOrderByAssignedAtDesc(String ngoEmail);

    List<Delivery> findByDeliveryAgentIdOrderByAssignedAtDesc(Long deliveryAgentId);

    List<Delivery> findAllByOrderByAssignedAtDesc();
}
