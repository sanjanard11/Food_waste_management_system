
package com.foodwaste.foodwaste.repository;

import com.foodwaste.foodwaste.model.FoodRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface FoodRequestRepository extends JpaRepository<FoodRequest, Long> {

    List<FoodRequest> findByDonationId(Long donationId);

    List<FoodRequest> findByDonationIdInOrderByRequestedAtDesc(List<Long> donationIds);

    List<FoodRequest> findByNgoIdOrderByRequestedAtDesc(Long ngoId);

    List<FoodRequest> findByContactEmailIgnoreCaseOrderByRequestedAtDesc(String contactEmail);

}
