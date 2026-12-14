
package com.foodwaste.foodwaste.repository;

import com.foodwaste.foodwaste.model.FoodDonation;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface FoodDonationRepository
        extends JpaRepository<FoodDonation, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM FoodDonation d WHERE d.id = :id")
    Optional<FoodDonation> findByIdForUpdate(
            @Param("id") Long id);

    // Find only available and unexpired food
    List<FoodDonation> findByStatusAndExpiryTimeAfter(
            String status, LocalDateTime currentTime);

    List<FoodDonation> findByDonorEmailIgnoreCaseOrderByIdDesc(String donorEmail);
}
