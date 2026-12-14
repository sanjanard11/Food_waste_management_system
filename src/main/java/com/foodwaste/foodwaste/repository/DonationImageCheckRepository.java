package com.foodwaste.foodwaste.repository;

import com.foodwaste.foodwaste.model.DonationImageCheck;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DonationImageCheckRepository extends JpaRepository<DonationImageCheck, Long> {

    List<DonationImageCheck> findBySha256(String sha256);

    Optional<DonationImageCheck> findByDonationId(Long donationId);

    List<DonationImageCheck> findByStatusInOrderByRiskScoreDescCreatedAtDesc(Collection<String> statuses);

    long countByDonorEmailIgnoreCaseAndStatus(String donorEmail, String status);

    long countByStatus(String status);
}
