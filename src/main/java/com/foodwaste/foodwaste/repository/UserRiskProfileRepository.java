package com.foodwaste.foodwaste.repository;

import com.foodwaste.foodwaste.model.UserRiskProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRiskProfileRepository extends JpaRepository<UserRiskProfile, Long> {

    Optional<UserRiskProfile> findFirstByRoleAndEmailIgnoreCaseOrderByIdDesc(String role, String email);

    long countByRegistrationIpAndCreatedAtAfter(String registrationIp, LocalDateTime since);

    boolean existsByPhone(String phone);

    List<UserRiskProfile> findByStatusInOrderByRiskScoreDescCreatedAtDesc(Collection<String> statuses);

    long countByStatus(String status);
}
