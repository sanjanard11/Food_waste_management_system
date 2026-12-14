
package com.foodwaste.foodwaste.repository;

import java.util.List;
import java.util.Optional;

import com.foodwaste.foodwaste.model.NGO;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NGORepository extends JpaRepository<NGO, Long> {

    // Find NGO using email
    Optional<NGO> findByEmail(String email);

    // Check whether email already exists
    boolean existsByEmail(String email);

    // Find all verified NGOs
    List<NGO> findByVerifiedTrue();

    // Find NGOs waiting for verification
    List<NGO> findByVerifiedFalseAndRejectedFalse();

    // Find verified NGOs having Firebase device tokens
    List<NGO> findByVerifiedTrueAndFcmTokenIsNotNull();

    // Find NGO using Firebase device token
    Optional<NGO> findByFcmToken(String fcmToken);
}
