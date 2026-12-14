package com.foodwaste.foodwaste.repository;

import com.foodwaste.foodwaste.model.DeliveryAgent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DeliveryAgentRepository extends JpaRepository<DeliveryAgent, Long> {

    Optional<DeliveryAgent> findByEmail(String email);

    boolean existsByEmail(String email);

    List<DeliveryAgent> findByActiveTrueOrderByNameAsc();
}
