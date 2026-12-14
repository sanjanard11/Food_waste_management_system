
package com.foodwaste.foodwaste.repository;

import com.foodwaste.foodwaste.model.FoodNotification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FoodNotificationRepository
        extends JpaRepository<FoodNotification, Long> {

    // NGO notification methods
    List<FoodNotification> findByNgoIdOrderByCreatedAtDesc(Long ngoId);

    long countByNgoIdAndReadFalse(Long ngoId);

    Optional<FoodNotification> findByIdAndNgoId(
            Long id, Long ngoId);

    List<FoodNotification> findByNgoIdAndReadFalse(Long ngoId);

    // Donor notification methods
    List<FoodNotification> findByDonorEmailOrderByCreatedAtDesc(
            String donorEmail);

    long countByDonorEmailAndReadFalse(String donorEmail);

    Optional<FoodNotification> findByIdAndDonorEmail(
            Long id, String donorEmail);

    List<FoodNotification> findByDonorEmailAndReadFalse(
            String donorEmail);

    List<FoodNotification> findByDonorEmailIgnoreCaseOrderByCreatedAtDesc(
            String donorEmail);

    long countByDonorEmailIgnoreCaseAndReadFalse(String donorEmail);

    Optional<FoodNotification> findByIdAndDonorEmailIgnoreCase(
            Long id, String donorEmail);

    List<FoodNotification> findByDonorEmailIgnoreCaseAndReadFalse(
            String donorEmail);

    // Admin notification methods
    List<FoodNotification> findByRecipientRoleOrderByCreatedAtDesc(
            String recipientRole);

    long countByRecipientRoleAndReadFalse(String recipientRole);

    Optional<FoodNotification> findByIdAndRecipientRole(
            Long id, String recipientRole);

    List<FoodNotification> findByRecipientRoleAndReadFalse(
            String recipientRole);

    boolean existsByDedupeKey(String dedupeKey);
}
