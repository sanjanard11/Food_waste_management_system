package com.foodwaste.foodwaste;

import com.foodwaste.foodwaste.controller.*;
import com.foodwaste.foodwaste.dto.*;
import com.foodwaste.foodwaste.model.*;
import com.foodwaste.foodwaste.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class Stage2DeliveryTrackingTests {

    @Autowired private DonorController donorController;
    @Autowired private NGOController ngoController;
    @Autowired private AdminController adminController;
    @Autowired private FoodDonationRepository donationRepository;
    @Autowired private FoodRequestController requestController;
    @Autowired private DeliveryAgentController agentController;
    @Autowired private DeliveryController deliveryController;

    @Test
    void fullStage2DeliveryLifecycleAndAccessControl() {
        String suffix = String.valueOf(System.nanoTime());

        // 1. Register & login owning Donor + unrelated Donor
        Donor donor = new Donor();
        donor.setDonorName("Test Donor " + suffix);
        donor.setEmail("donor-" + suffix + "@test.local");
        donor.setPassword("pass1234");
        ResponseEntity<?> donorReg = donorController.register(donor);
        assertEquals(HttpStatus.CREATED, donorReg.getStatusCode());

        ResponseEntity<?> donorLogin = donorController.login(Map.of(
                "email", donor.getEmail(),
                "password", "pass1234"
        ));
        assertEquals(HttpStatus.OK, donorLogin.getStatusCode());
        String donorToken = (String) ((Map<?, ?>) donorLogin.getBody()).get("authToken");
        assertNotNull(donorToken);

        Donor otherDonor = new Donor();
        otherDonor.setDonorName("Other Donor " + suffix);
        otherDonor.setEmail("other-donor-" + suffix + "@test.local");
        otherDonor.setPassword("pass1234");
        donorController.register(otherDonor);
        String otherDonorToken = (String) ((Map<?, ?>) donorController.login(Map.of(
                "email", otherDonor.getEmail(),
                "password", "pass1234"
        )).getBody()).get("authToken");

        // 2. Register, verify, and login assigned NGO + unrelated NGO
        NGO ngo = new NGO();
        ngo.setNgoName("Test NGO " + suffix);
        ngo.setEmail("ngo-" + suffix + "@test.local");
        ngo.setPassword("pass1234");
        ResponseEntity<?> ngoReg = ngoController.registerNGO(ngo);
        assertEquals(HttpStatus.CREATED, ngoReg.getStatusCode());
        Long ngoId = ((Number) ((Map<?, ?>) ngoReg.getBody()).get("ngoId")).longValue();
        ngoController.approveNGO(ngoId);

        String ngoToken = (String) ((Map<?, ?>) ngoController.loginNGO(Map.of(
                "email", ngo.getEmail(),
                "password", "pass1234"
        )).getBody()).get("authToken");
        assertNotNull(ngoToken);

        NGO otherNgo = new NGO();
        otherNgo.setNgoName("Other NGO " + suffix);
        otherNgo.setEmail("other-ngo-" + suffix + "@test.local");
        otherNgo.setPassword("pass1234");
        Long otherNgoId = ((Number) ((Map<?, ?>) ngoController.registerNGO(otherNgo).getBody()).get("ngoId")).longValue();
        ngoController.approveNGO(otherNgoId);
        String otherNgoToken = (String) ((Map<?, ?>) ngoController.loginNGO(Map.of(
                "email", otherNgo.getEmail(),
                "password", "pass1234"
        )).getBody()).get("authToken");

        // 3. Register & login Admin
        String adminEmail = "admin-" + suffix + "@test.local";
        adminController.registerAdmin(Map.of(
                "adminName", "Admin " + suffix,
                "email", adminEmail,
                "password", "pass1234"
        ));
        String adminToken = (String) ((Map<?, ?>) adminController.loginAdmin(Map.of(
                "email", adminEmail,
                "password", "pass1234"
        )).getBody()).get("authToken");
        assertNotNull(adminToken);

        // 4. Register & login Delivery Agent + unrelated Agent
        DeliveryAgent agent = new DeliveryAgent();
        agent.setName("Agent " + suffix);
        agent.setEmail("agent-" + suffix + "@test.local");
        agent.setContactNumber("9876543210");
        agent.setPassword("pass1234");
        ResponseEntity<?> agentReg = agentController.register(agent);
        assertEquals(HttpStatus.CREATED, agentReg.getStatusCode());
        Long agentId = ((Number) ((Map<?, ?>) agentReg.getBody()).get("agentId")).longValue();

        String agentToken = (String) ((Map<?, ?>) agentController.login(Map.of(
                "email", agent.getEmail(),
                "password", "pass1234"
        )).getBody()).get("authToken");
        assertNotNull(agentToken);

        // 5. Create FoodDonation and PENDING FoodRequest
        FoodDonation donation = new FoodDonation();
        donation.setDonorName(donor.getDonorName());
        donation.setDonorEmail(donor.getEmail());
        donation.setFoodName("Rice & Curry");
        donation.setQuantity(20);
        donation.setRemainingQuantity(20);
        donation.setStatus("AVAILABLE");
        donation.setLocation("MG Road");
        donation.setPreparedAt(LocalDateTime.now().minusMinutes(10));
        donation.setExpiryTime(LocalDateTime.now().plusHours(4));
        FoodDonation savedDonation = donationRepository.save(donation);

        FoodRequest req = new FoodRequest();
        req.setDonationId(savedDonation.getId());
        req.setNgoId(ngoId);
        req.setNgoName(ngo.getNgoName());
        req.setContactEmail(ngo.getEmail());
        req.setRequestedQuantity(10);
        FoodRequest savedReq = requestController.createRequest(req);
        assertEquals("PENDING", savedReq.getStatus());

        // Cannot assign delivery before approval
        DeliveryAssignRequest assignReq = new DeliveryAssignRequest();
        assignReq.setFoodRequestId(savedReq.getId());
        assignReq.setDeliveryAgentId(agentId);
        ResponseStatusException beforeApproveEx = assertThrows(ResponseStatusException.class,
                () -> deliveryController.assignDelivery("Bearer " + donorToken, assignReq));
        assertEquals(HttpStatus.BAD_REQUEST, beforeApproveEx.getStatusCode());

        // 6. Approve request -> unrelated donor cannot assign -> owning donor assigns
        FoodRequest approvedReq = requestController.approveRequest(savedReq.getId(), Map.of("approvedQuantity", 10));
        assertEquals("APPROVED", approvedReq.getStatus());

        ResponseStatusException wrongDonorAssignEx = assertThrows(ResponseStatusException.class,
                () -> deliveryController.assignDelivery("Bearer " + otherDonorToken, assignReq));
        assertEquals(HttpStatus.FORBIDDEN, wrongDonorAssignEx.getStatusCode());

        ResponseEntity<DeliveryResponse> assignedRes =
                deliveryController.assignDelivery("Bearer " + donorToken, assignReq);
        assertEquals(HttpStatus.CREATED, assignedRes.getStatusCode());
        DeliveryResponse delivery = assignedRes.getBody();
        assertNotNull(delivery);
        assertEquals("DELIVERY_AGENT_ASSIGNED", delivery.getStatus());
        assertEquals(1, delivery.getStatusStep());
        assertFalse(delivery.isTrackingEnabled());

        Long deliveryId = delivery.getId();

        // 7. Access control checks: missing token -> 401; unrelated donor/NGO -> 403; authorized -> 200
        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ResponseStatusException.class,
                () -> deliveryController.getDeliveryById(null, deliveryId)).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> deliveryController.getDeliveryById("Bearer " + otherDonorToken, deliveryId)).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> deliveryController.getDeliveryById("Bearer " + otherNgoToken, deliveryId)).getStatusCode());

        assertEquals(HttpStatus.OK, deliveryController.getDeliveryById("Bearer " + donorToken, deliveryId).getStatusCode());
        assertEquals(HttpStatus.OK, deliveryController.getDeliveryById("Bearer " + ngoToken, deliveryId).getStatusCode());
        assertEquals(HttpStatus.OK, deliveryController.getDeliveryById("Bearer " + agentToken, deliveryId).getStatusCode());
        assertEquals(HttpStatus.OK, deliveryController.getDeliveryById("Bearer " + adminToken, deliveryId).getStatusCode());

        // 8. Location update rejected without consent
        DeliveryLocationUpdateRequest locReq = new DeliveryLocationUpdateRequest();
        locReq.setLatitude(12.9716);
        locReq.setLongitude(77.5946);
        locReq.setAccuracyMeters(20.0);
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> deliveryController.updateLocation("Bearer " + agentToken, deliveryId, locReq)).getStatusCode());

        // 9. NGO sets destination coordinates & Agent grants consent -> location + ETA work
        deliveryController.updateDestination("Bearer " + ngoToken, deliveryId,
                Map.of("destinationLat", 12.9816, "destinationLng", 77.6046));
        deliveryController.updateTrackingConsent("Bearer " + agentToken, deliveryId, Map.of("enabled", true));

        DeliveryResponse withLoc = deliveryController.updateLocation("Bearer " + agentToken, deliveryId, locReq).getBody();
        assertNotNull(withLoc);
        assertTrue(withLoc.isTrackingEnabled());
        assertEquals(12.9716, withLoc.getCurrentLat());
        assertNotNull(withLoc.getEstimatedArrivalMinutes());
        assertTrue(withLoc.getEstimatedArrivalMinutes() >= 1);

        // 10. Advance through all 5 delivery stages + reject backward transition
        DeliveryStatusUpdateRequest step2 = new DeliveryStatusUpdateRequest();
        step2.setStatus("FOOD_PICKED_UP");
        assertEquals(2, deliveryController.updateStatus("Bearer " + agentToken, deliveryId, step2).getBody().getStatusStep());

        DeliveryStatusUpdateRequest step3 = new DeliveryStatusUpdateRequest();
        step3.setStatus("ON_THE_WAY");
        assertEquals(3, deliveryController.updateStatus("Bearer " + agentToken, deliveryId, step3).getBody().getStatusStep());

        // Backward rejected
        DeliveryStatusUpdateRequest backward = new DeliveryStatusUpdateRequest();
        backward.setStatus("FOOD_PICKED_UP");
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> deliveryController.updateStatus("Bearer " + agentToken, deliveryId, backward)).getStatusCode());

        DeliveryStatusUpdateRequest step4 = new DeliveryStatusUpdateRequest();
        step4.setStatus("REACHED_NGO_LOCATION");
        assertEquals(4, deliveryController.updateStatus("Bearer " + agentToken, deliveryId, step4).getBody().getStatusStep());

        DeliveryStatusUpdateRequest step5 = new DeliveryStatusUpdateRequest();
        step5.setStatus("DELIVERY_COMPLETED");
        DeliveryResponse completed = deliveryController.updateStatus("Bearer " + agentToken, deliveryId, step5).getBody();
        assertNotNull(completed);
        assertEquals("DELIVERY_COMPLETED", completed.getStatus());
        assertEquals(5, completed.getStatusStep());
        assertFalse(completed.isTrackingEnabled());
        assertNull(completed.getCurrentLat());

        // Location rejected after completion
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> deliveryController.updateLocation("Bearer " + agentToken, deliveryId, locReq)).getStatusCode());

        // Donor & NGO filtered lists include the delivery
        List<DeliveryResponse> donorList = deliveryController.getMyDeliveries("Bearer " + donorToken).getBody();
        assertTrue(donorList != null && donorList.stream().anyMatch(d -> d.getId().equals(deliveryId)));
    }
}
