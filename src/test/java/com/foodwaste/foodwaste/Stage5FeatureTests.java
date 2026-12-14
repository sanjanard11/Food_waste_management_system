package com.foodwaste.foodwaste;

import com.foodwaste.foodwaste.controller.*;
import com.foodwaste.foodwaste.dto.DeliveryAssignRequest;
import com.foodwaste.foodwaste.dto.DeliveryResponse;
import com.foodwaste.foodwaste.dto.DeliveryStatusUpdateRequest;
import com.foodwaste.foodwaste.model.*;
import com.foodwaste.foodwaste.repository.*;
import com.foodwaste.foodwaste.service.ImageVerificationService;
import com.foodwaste.foodwaste.service.LocalFoodClassifier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class Stage5FeatureTests {

    @Autowired private DonorController donorController;
    @Autowired private NGOController ngoController;
    @Autowired private AdminController adminController;
    @Autowired private DeliveryAgentController agentController;
    @Autowired private DeliveryController deliveryController;
    @Autowired private FoodDonationController donationController;
    @Autowired private FoodRequestController requestController;
    @Autowired private FoodNotificationController notificationController;

    @Autowired private FoodDonationRepository donationRepository;
    @Autowired private FoodNotificationRepository notificationRepository;
    @Autowired private DonationImageCheckRepository imageCheckRepository;
    @Autowired private com.foodwaste.foodwaste.service.GoogleVisionClient googleVisionClient;

    private byte[] loadResource(String path) throws Exception {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(path)) {
            assertNotNull(in, "Missing test resource: " + path);
            return in.readAllBytes();
        }
    }

    private byte[] blankWhitePng() throws Exception {
        BufferedImage img = new BufferedImage(400, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 400, 400);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    @Test
    void feature1FoodImageAcceptedNonFoodRejectedAndDonationSubmitted() throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        Donor donor = new Donor();
        donor.setDonorName("Camera Donor " + suffix);
        donor.setEmail("cam-donor-" + suffix + "@test.local");
        donor.setPhone("9876500111");
        donor.setPassword("pass1234");
        assertEquals(HttpStatus.CREATED, donorController.register(donor).getStatusCode());

        String donorToken = (String) ((Map<?, ?>) donorController.login(Map.of(
                "email", donor.getEmail(),
                "password", "pass1234"
        )).getBody()).get("authToken");
        assertNotNull(donorToken);

        // 1. Non-food document image must be rejected
        MockMultipartFile docFile = new MockMultipartFile(
                "image", "doc.jpg", "image/jpeg", loadResource("fixtures/nonfood_invoice.jpg"));
        ResponseEntity<?> docRes = donationController.verifyImage("Bearer " + donorToken, docFile, "CAMERA");
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, docRes.getStatusCode());
        Map<?, ?> docBody = (Map<?, ?>) docRes.getBody();
        assertNotNull(docBody);
        assertEquals(Boolean.FALSE, docBody.get("verified"));
        assertNull(docBody.get("verificationId"));
        assertEquals("REJECTED_DOCUMENT", docBody.get("decision"));
        assertEquals("Documents, certificates and screenshots are not accepted. Please capture or upload a genuine food photograph.", docBody.get("message"));

        // 2. Non-food person portrait must be rejected
        MockMultipartFile portraitFile = new MockMultipartFile(
                "image", "person.jpg", "image/jpeg", loadResource("fixtures/nonfood_portrait.jpg"));
        ResponseEntity<?> personRes = donationController.verifyImage("Bearer " + donorToken, portraitFile, "CAMERA");
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, personRes.getStatusCode());
        Map<?, ?> personBody = (Map<?, ?>) personRes.getBody();
        assertEquals(Boolean.FALSE, personBody.get("verified"));
        assertEquals("REJECTED_PERSON", personBody.get("decision"));
        assertEquals("Person photographs are not accepted. Please upload an actual food image.", personBody.get("message"));

        // 3. Screenshots (homepage.png and mobile.png) must be rejected
        MockMultipartFile screenFile = new MockMultipartFile(
                "image", "screen.png", "image/png", loadResource("static/screenshots/homepage.png"));
        ResponseEntity<?> screenRes = donationController.verifyImage("Bearer " + donorToken, screenFile, "CAMERA");
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, screenRes.getStatusCode());
        assertEquals(Boolean.FALSE, ((Map<?, ?>) screenRes.getBody()).get("verified"));

        MockMultipartFile mobileScreenFile = new MockMultipartFile(
                "image", "mobile.png", "image/png", loadResource("static/screenshots/mobile.png"));
        ResponseEntity<?> mobileRes = donationController.verifyImage("Bearer " + donorToken, mobileScreenFile, "CAMERA");
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, mobileRes.getStatusCode());
        assertEquals(Boolean.FALSE, ((Map<?, ?>) mobileRes.getBody()).get("verified"));

        // 4. Blank / flat / solid-color image must be rejected
        MockMultipartFile blankFile = new MockMultipartFile(
                "image", "blank.png", "image/png", blankWhitePng());
        ResponseEntity<?> blankRes = donationController.verifyImage("Bearer " + donorToken, blankFile, "CAMERA");
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, blankRes.getStatusCode());
        assertEquals(Boolean.FALSE, ((Map<?, ?>) blankRes.getBody()).get("verified"));

        // 5. Retake with actual food image -> accepted!
        MockMultipartFile foodFile = new MockMultipartFile(
                "image", "thali.jpg", "image/jpeg", loadResource("fixtures/food_thali.jpg"));
        ResponseEntity<?> foodRes = donationController.verifyImage("Bearer " + donorToken, foodFile, "CAMERA");
        assertEquals(HttpStatus.OK, foodRes.getStatusCode());
        Map<?, ?> foodBody = (Map<?, ?>) foodRes.getBody();
        assertNotNull(foodBody);
        assertEquals(Boolean.TRUE, foodBody.get("verified"));
        assertEquals("VERIFIED", foodBody.get("decision"));
        assertEquals(Boolean.FALSE, foodBody.get("heldForReview"));
        Long verificationId = ((Number) foodBody.get("verificationId")).longValue();
        String imageSha256 = (String) foodBody.get("imageSha256");
        assertNotNull(verificationId);
        assertNotNull(imageSha256);

        // 5b. Submitting with mismatched image SHA-256 must fail
        LocalDateTime prepared = LocalDateTime.now().minusMinutes(15);
        LocalDateTime expiry = LocalDateTime.now().plusHours(4);
        ResponseEntity<?> mismatchRes = donationController.createDonationWithImage(
                "Bearer " + donorToken,
                donor.getDonorName(),
                donor.getEmail(),
                "Veg Thali Meal",
                15,
                "Indiranagar",
                prepared.toString(),
                expiry.toString(),
                verificationId,
                "0000000000000000000000000000000000000000000000000000000000000000",
                12.9716,
                77.5946
        );
        assertEquals(HttpStatus.BAD_REQUEST, mismatchRes.getStatusCode());

        // 6. Submit donation with matching verificationId and SHA-256 -> visible in Available Food with imageUrl
        ResponseEntity<?> submitRes = donationController.createDonationWithImage(
                "Bearer " + donorToken,
                donor.getDonorName(),
                donor.getEmail(),
                "Veg Thali Meal",
                15,
                "Indiranagar",
                prepared.toString(),
                expiry.toString(),
                verificationId,
                imageSha256,
                12.9716,
                77.5946
        );
        assertEquals(HttpStatus.CREATED, submitRes.getStatusCode());
        Map<?, ?> submitBody = (Map<?, ?>) submitRes.getBody();
        Long donationId = ((Number) submitBody.get("donationId")).longValue();
        assertEquals("AVAILABLE", submitBody.get("status"));

        FoodDonation saved = donationRepository.findById(donationId).orElseThrow();
        assertNotNull(saved.getImageUrl());
        assertTrue(saved.getImageUrl().startsWith("/api/donations/images/"));
        assertTrue(donationController.getAvailableDonations().stream().anyMatch(d -> d.getId().equals(donationId)));
    }

    @Test
    void feature1ClassifierFailureNeverSilentlyPasses() throws Exception {
        LocalFoodClassifier brokenClassifier = new LocalFoodClassifier(
                true, "models/does-not-exist.onnx", "models/food-prompts.json", 0.70, 0.020);
        ImageVerificationService svc = new ImageVerificationService(
                imageCheckRepository,
                googleVisionClient,
                brokenClassifier,
                "uploads/donation-images",
                0.50,
                "review"
        );
        ImageVerificationService.VerificationResult result = svc.verify(
                loadResource("fixtures/food_thali.jpg"), "thali.jpg", "someone@test.local", "CAMERA");
        assertFalse(result.verified(), "Classifier load error must NOT silently pass");
        assertNull(result.verificationId());
        assertEquals("UNAVAILABLE", result.decision());
    }

    @Test
    void feature1GoogleVisionFailureOrNonFoodNeverApproves() throws Exception {
        LocalFoodClassifier workingLocal = new LocalFoodClassifier(
                true, "models/mobileclip_s0_vision_fp16.onnx", "models/food-prompts.json", 0.90, 0.030);

        // 1. Google Vision enabled but unavailable -> must NOT approve
        com.foodwaste.foodwaste.service.GoogleVisionClient failingVision = new com.foodwaste.foodwaste.service.GoogleVisionClient(
                true, "bad-key", "firebase/foodsync-64a72-4674efb65b63.json") {
            @Override
            public VisionResult analyze(byte[] imageBytes) {
                return new VisionResult(false, "Timeout", List.of(), 0, 0);
            }
        };
        ImageVerificationService unavailableSvc = new ImageVerificationService(
                imageCheckRepository, failingVision, workingLocal, "uploads/donation-images", 0.65, "block");
        ImageVerificationService.VerificationResult unavailRes = unavailableSvc.verify(
                loadResource("fixtures/food_thali.jpg"), "thali.jpg", "vision-fail@test.local", "CAMERA");
        assertFalse(unavailRes.verified());
        assertNull(unavailRes.verificationId());
        assertEquals("UNAVAILABLE", unavailRes.decision());

        // 2. Google Vision enabled and detects person-only -> must reject even if local passed
        com.foodwaste.foodwaste.service.GoogleVisionClient personVision = new com.foodwaste.foodwaste.service.GoogleVisionClient(
                true, "ok-key", "firebase/foodsync-64a72-4674efb65b63.json") {
            @Override
            public VisionResult analyze(byte[] imageBytes) {
                return new VisionResult(true, null, List.of(
                        new com.foodwaste.foodwaste.security.FoodLabelAnalyzer.Label("Person", 0.95),
                        new com.foodwaste.foodwaste.security.FoodLabelAnalyzer.Label("Selfie", 0.92)), 0, 0);
            }
        };
        ImageVerificationService personSvc = new ImageVerificationService(
                imageCheckRepository, personVision, workingLocal, "uploads/donation-images", 0.65, "block");
        ImageVerificationService.VerificationResult personRes = personSvc.verify(
                loadResource("fixtures/food_thali.jpg"), "thali.jpg", "vision-person@test.local", "CAMERA");
        assertFalse(personRes.verified());
        assertEquals("REJECTED_PERSON", personRes.decision());

        // 3. Google Vision enabled and returns only generic "Food" (64%) -> must NOT verify
        com.foodwaste.foodwaste.service.GoogleVisionClient genericVision = new com.foodwaste.foodwaste.service.GoogleVisionClient(
                true, "ok-key", "firebase/foodsync-64a72-4674efb65b63.json") {
            @Override
            public VisionResult analyze(byte[] imageBytes) {
                return new VisionResult(true, null, List.of(
                        new com.foodwaste.foodwaste.security.FoodLabelAnalyzer.Label("Food", 0.64)), 0, 0);
            }
        };
        ImageVerificationService genericSvc = new ImageVerificationService(
                imageCheckRepository, genericVision, workingLocal, "uploads/donation-images", 0.65, "block");
        ImageVerificationService.VerificationResult genericRes = genericSvc.verify(
                loadResource("fixtures/food_thali.jpg"), "thali.jpg", "vision-generic@test.local", "CAMERA");
        assertFalse(genericRes.verified());
        assertEquals("REJECTED_NOT_FOOD", genericRes.decision());

        // 4. Google Vision enabled and returns confident food dish labels -> verified!
        com.foodwaste.foodwaste.service.GoogleVisionClient foodVision = new com.foodwaste.foodwaste.service.GoogleVisionClient(
                true, "ok-key", "firebase/foodsync-64a72-4674efb65b63.json") {
            @Override
            public VisionResult analyze(byte[] imageBytes) {
                return new VisionResult(true, null, List.of(
                        new com.foodwaste.foodwaste.security.FoodLabelAnalyzer.Label("Biryani", 0.92),
                        new com.foodwaste.foodwaste.security.FoodLabelAnalyzer.Label("Rice", 0.90),
                        new com.foodwaste.foodwaste.security.FoodLabelAnalyzer.Label("Dish", 0.94)), 0, 0);
            }
        };
        ImageVerificationService okSvc = new ImageVerificationService(
                imageCheckRepository, foodVision, workingLocal, "uploads/donation-images", 0.65, "block");
        ImageVerificationService.VerificationResult okRes = okSvc.verify(
                loadResource("fixtures/food_thali.jpg"), "thali.jpg", "vision-ok@test.local", "CAMERA");
        assertTrue(okRes.verified());
        assertNotNull(okRes.verificationId());
        assertEquals("VERIFIED", okRes.decision());
    }

    @Test
    void feature2DeliveryDeliveredDuplicateProtectionMultiNgoAndNotifications() {
        String suffix = String.valueOf(System.nanoTime());

        // Donors: owning donor + unrelated donor
        Donor donor = new Donor();
        donor.setDonorName("Owner Donor " + suffix);
        donor.setEmail("owner-" + suffix + "@test.local");
        donor.setPhone("9900112233");
        donor.setPassword("pass1234");
        donorController.register(donor);
        String donorToken = (String) ((Map<?, ?>) donorController.login(Map.of(
                "email", donor.getEmail(), "password", "pass1234")).getBody()).get("authToken");

        Donor otherDonor = new Donor();
        otherDonor.setDonorName("Other Donor " + suffix);
        otherDonor.setEmail("other-" + suffix + "@test.local");
        otherDonor.setPassword("pass1234");
        donorController.register(otherDonor);

        // Two NGOs sharing one donation
        NGO ngo1 = new NGO();
        ngo1.setNgoName("Helping Hands " + suffix);
        ngo1.setEmail("ngo1-" + suffix + "@test.local");
        ngo1.setPhone("9811111111");
        ngo1.setAddress("Koramangala");
        ngo1.setPassword("pass1234");
        Long ngo1Id = ((Number) ((Map<?, ?>) ngoController.registerNGO(ngo1).getBody()).get("ngoId")).longValue();
        ngoController.approveNGO(ngo1Id);

        NGO ngo2 = new NGO();
        ngo2.setNgoName("Care Trust " + suffix);
        ngo2.setEmail("ngo2-" + suffix + "@test.local");
        ngo2.setPhone("9822222222");
        ngo2.setAddress("Jayanagar");
        ngo2.setPassword("pass1234");
        Long ngo2Id = ((Number) ((Map<?, ?>) ngoController.registerNGO(ngo2).getBody()).get("ngoId")).longValue();
        ngoController.approveNGO(ngo2Id);

        // Admin
        String adminEmail = "admin2-" + suffix + "@test.local";
        adminController.registerAdmin(Map.of(
                "adminName", "Admin " + suffix, "email", adminEmail, "password", "pass1234"));
        String adminToken = (String) ((Map<?, ?>) adminController.loginAdmin(Map.of(
                "email", adminEmail, "password", "pass1234")).getBody()).get("authToken");

        // Delivery Agent + unrelated Delivery Agent
        DeliveryAgent agent = new DeliveryAgent();
        agent.setName("Ravi Kumar");
        agent.setEmail("agent-" + suffix + "@test.local");
        agent.setContactNumber("9988776655");
        agent.setPassword("pass1234");
        Long agentId = ((Number) ((Map<?, ?>) agentController.register(agent).getBody()).get("agentId")).longValue();
        String agentToken = (String) ((Map<?, ?>) agentController.login(Map.of(
                "email", agent.getEmail(), "password", "pass1234")).getBody()).get("authToken");

        DeliveryAgent otherAgent = new DeliveryAgent();
        otherAgent.setName("Other Agent");
        otherAgent.setEmail("other-agent-" + suffix + "@test.local");
        otherAgent.setContactNumber("9000000000");
        otherAgent.setPassword("pass1234");
        agentController.register(otherAgent);
        String otherAgentToken = (String) ((Map<?, ?>) agentController.login(Map.of(
                "email", otherAgent.getEmail(), "password", "pass1234")).getBody()).get("authToken");

        // Create donation (20 units)
        FoodDonation donation = new FoodDonation();
        donation.setDonorName(donor.getDonorName());
        donation.setDonorEmail(donor.getEmail());
        donation.setFoodName("Vegetable Pulao");
        donation.setQuantity(20);
        donation.setRemainingQuantity(20);
        donation.setStatus("AVAILABLE");
        donation.setLocation("MG Road");
        donation.setPreparedAt(LocalDateTime.now().minusMinutes(20));
        donation.setExpiryTime(LocalDateTime.now().plusHours(5));
        FoodDonation savedDonation = donationRepository.save(donation);

        // Two NGO requests: 12 units + 8 units
        FoodRequest req1 = new FoodRequest();
        req1.setDonationId(savedDonation.getId());
        req1.setNgoId(ngo1Id);
        req1.setNgoName(ngo1.getNgoName());
        req1.setContactEmail(ngo1.getEmail());
        req1.setRequestedQuantity(12);
        FoodRequest savedReq1 = requestController.createRequest(req1);
        requestController.approveRequest(savedReq1.getId(), Map.of("approvedQuantity", 12));

        FoodRequest req2 = new FoodRequest();
        req2.setDonationId(savedDonation.getId());
        req2.setNgoId(ngo2Id);
        req2.setNgoName(ngo2.getNgoName());
        req2.setContactEmail(ngo2.getEmail());
        req2.setRequestedQuantity(8);
        FoodRequest savedReq2 = requestController.createRequest(req2);
        requestController.approveRequest(savedReq2.getId(), Map.of("approvedQuantity", 8));

        long adminBefore = notificationRepository.countByRecipientRoleAndReadFalse("ADMIN");

        // Admin assigns Delivery 1 & Delivery 2 -> NO delivery-success notifications yet!
        DeliveryAssignRequest assign1 = new DeliveryAssignRequest();
        assign1.setFoodRequestId(savedReq1.getId());
        assign1.setDeliveryAgentId(agentId);
        DeliveryResponse del1 = deliveryController.assignDelivery("Bearer " + adminToken, assign1).getBody();
        assertNotNull(del1);
        assertEquals("9900112233", del1.getDonorPhone());
        assertEquals("9811111111", del1.getNgoPhone());

        DeliveryAssignRequest assign2 = new DeliveryAssignRequest();
        assign2.setFoodRequestId(savedReq2.getId());
        assign2.setDeliveryAgentId(agentId);
        DeliveryResponse del2 = deliveryController.assignDelivery("Bearer " + adminToken, assign2).getBody();
        assertNotNull(del2);

        assertEquals(adminBefore, notificationRepository.countByRecipientRoleAndReadFalse("ADMIN"),
                "Assignment must not trigger delivery-success notifications");
        assertEquals(0, notificationController.getDonorNotifications(donor.getEmail()).size());

        // Unrelated agent cannot mark delivered
        DeliveryStatusUpdateRequest deliverReq = new DeliveryStatusUpdateRequest();
        deliverReq.setStatus("DELIVERED");
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> deliveryController.updateStatus("Bearer " + otherAgentToken, del1.getId(), deliverReq)).getStatusCode());

        // Assigned agent marks Delivery 1 as DELIVERED
        DeliveryResponse done1 = deliveryController.updateStatus("Bearer " + agentToken, del1.getId(), deliverReq).getBody();
        assertNotNull(done1);
        assertEquals("DELIVERED", done1.getStatus());
        assertEquals(5, done1.getStatusStep());
        assertEquals("Delivered", done1.getStatusLabel());

        // Delivery 2 is still pending -> overall donation must NOT be DELIVERED yet!
        FoodDonation afterFirst = donationRepository.findById(savedDonation.getId()).orElseThrow();
        assertEquals("PARTIALLY_DELIVERED", afterFirst.getDeliveryStatus());
        assertNotEquals("DELIVERED", afterFirst.getStatus());

        // Duplicate confirmation refused with 409 Conflict and no extra notifications
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> deliveryController.updateStatus("Bearer " + agentToken, del1.getId(), deliverReq)).getStatusCode());

        // Admin received exactly 1 new notification; original donor received 1; unrelated donor received 0
        List<FoodNotification> adminNotes1 = notificationController.getAdminNotifications("Bearer " + adminToken)
                .stream().filter(n -> del1.getId().equals(n.getDeliveryId())).toList();
        assertEquals(1, adminNotes1.size());
        assertTrue(adminNotes1.get(0).getMessage().contains("Delivery Successful! Vegetable Pulao has been successfully delivered to " + ngo1.getNgoName() + "."));
        assertTrue(adminNotes1.get(0).getMessage().contains("Delivered by: Ravi Kumar"));
        assertTrue(adminNotes1.get(0).getMessage().contains("Quantity delivered: 12 units"));

        List<FoodNotification> donorNotes1 = notificationController.getDonorNotifications(donor.getEmail());
        assertEquals(1, donorNotes1.size());
        assertTrue(donorNotes1.get(0).getMessage().contains("Your donated food Vegetable Pulao has been successfully delivered to " + ngo1.getNgoName() + ". Thank you for helping reduce food waste!"));
        assertTrue(donorNotes1.get(0).getMessage().contains("Quantity delivered: 12 units. Status: DELIVERED."));
        assertEquals(0, notificationController.getDonorNotifications(otherDonor.getEmail()).size());

        // Non-admin cannot access admin notifications
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> notificationController.getAdminNotifications("Bearer " + donorToken)).getStatusCode());

        // Mark Delivery 2 as DELIVERED -> overall donation now becomes DELIVERED!
        DeliveryResponse done2 = deliveryController.updateStatus("Bearer " + agentToken, del2.getId(), deliverReq).getBody();
        assertNotNull(done2);
        assertEquals("DELIVERED", done2.getStatus());

        FoodDonation afterSecond = donationRepository.findById(savedDonation.getId()).orElseThrow();
        assertEquals("DELIVERED", afterSecond.getDeliveryStatus());
        assertEquals("DELIVERED", afterSecond.getStatus());

        // Donor now has 2 notifications (one per NGO delivery), mark one as read
        List<FoodNotification> donorNotes2 = notificationController.getDonorNotifications(donor.getEmail());
        assertEquals(2, donorNotes2.size());
        assertEquals(2L, notificationController.getDonorUnreadCount(donor.getEmail()).get("unreadCount"));
        notificationController.markDonorAsRead(donor.getEmail(), donorNotes2.get(0).getId());
        assertEquals(1L, notificationController.getDonorUnreadCount(donor.getEmail()).get("unreadCount"));

        // Mark admin notification as read
        notificationController.markAdminAsRead("Bearer " + adminToken, adminNotes1.get(0).getId());
        assertTrue(notificationRepository.findById(adminNotes1.get(0).getId()).orElseThrow().isRead());
    }
}
