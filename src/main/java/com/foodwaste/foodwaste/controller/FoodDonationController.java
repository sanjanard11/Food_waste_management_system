
package com.foodwaste.foodwaste.controller;

import com.foodwaste.foodwaste.model.FoodDonation;
import com.foodwaste.foodwaste.model.NGO;

import com.foodwaste.foodwaste.service.FoodDonationService;
import com.foodwaste.foodwaste.service.FirebaseNotificationService;
import com.foodwaste.foodwaste.service.AuthTokenService;
import com.foodwaste.foodwaste.service.ImageVerificationService;
import com.foodwaste.foodwaste.model.DonationImageCheck;

import com.foodwaste.foodwaste.repository.NGORepository;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/donations")
@CrossOrigin(origins = "*")
public class FoodDonationController {

    private final FoodDonationService service;
    private final NGORepository ngoRepository;
    private final FirebaseNotificationService firebaseService;
    private final ImageVerificationService imageService;
    private final AuthTokenService authTokenService;

    public FoodDonationController(
            FoodDonationService service,
            NGORepository ngoRepository,
            FirebaseNotificationService firebaseService,
            ImageVerificationService imageService,
            AuthTokenService authTokenService) {

        this.service = service;
        this.ngoRepository = ngoRepository;
        this.firebaseService = firebaseService;
        this.imageService = imageService;
        this.authTokenService = authTokenService;
    }

    private String validateDonation(FoodDonation donation) {

        if (donation == null) {
            return "Donation details are required";
        }

        if (donation.getDonorName() == null ||
            donation.getDonorName().isBlank()) {
            return "Donor name is required";
        }

        // Validate donor email
        if (donation.getDonorEmail() == null ||
            donation.getDonorEmail().isBlank() ||
            !donation.getDonorEmail().contains("@")) {
            return "Valid donor email is required. Please login again.";
        }

        if (donation.getFoodName() == null ||
            donation.getFoodName().isBlank()) {
            return "Food name is required";
        }

        if (donation.getQuantity() == null ||
            donation.getQuantity() <= 0) {
            return "Quantity must be greater than zero";
        }

        if (donation.getLocation() == null ||
            donation.getLocation().isBlank()) {
            return "Location is required";
        }

        if (donation.getPreparedAt() == null ||
            donation.getExpiryTime() == null) {
            return "Preparation and expiry times are required";
        }

        if (!donation.getExpiryTime().isAfter(
                donation.getPreparedAt())) {
            return "Expiry time must be after preparation time";
        }

        return null;
    }

    // Send notification to verified NGOs
    private void notifyNGOs(FoodDonation donation) {

        List<NGO> ngos =
                ngoRepository.findByVerifiedTrueAndFcmTokenIsNotNull();

        for (NGO ngo : ngos) {

            try {
                if (ngo.getFcmToken() == null ||
                    ngo.getFcmToken().isBlank()) {
                    continue;
                }

                String title = "New Food Available!";

                String message =
                        donation.getFoodName() +
                        " - " + donation.getQuantity() +
                        " available. Location: " +
                        donation.getLocation();

                firebaseService.sendNotification(
                        ngo.getFcmToken(),
                        title,
                        message
                );

            } catch (Exception e) {
                System.err.println(
                    "Notification failed for NGO: " +
                    ngo.getNgoName()
                );

                e.printStackTrace();
            }
        }
    }

    // Create donation and notify NGOs
    @PostMapping
    public ResponseEntity<?> createDonation(
            @RequestBody FoodDonation donation) {

        String error = validateDonation(donation);

        if (error != null) {
            return ResponseEntity.badRequest().body(error);
        }

        if (donation.getStatus() == null ||
            donation.getStatus().isBlank()) {
            donation.setStatus("AVAILABLE");
        }

        // A client must never be able to claim a "verified" photo through plain JSON
        donation.setImageUrl(null);
        donation.setImageRiskLevel(null);

        FoodDonation savedDonation =
                service.addDonation(donation);

        // Notify verified NGOs after saving donation
        notifyNGOs(savedDonation);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(savedDonation);
    }

    // STEP 1 - verify the food photo (file checks, duplicates, Google Vision).
    // Nothing is created for NGOs here; the donor gets a verificationId only if the photo passes.
    @PostMapping(value = "/verify-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> verifyImage(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestParam("image") MultipartFile image,
            @RequestParam(value = "captureSource", defaultValue = "GALLERY") String captureSource) {

        AuthTokenService.AuthenticatedUser actor = authTokenService.requireAuth(authHeader);

        if (!"DONOR".equals(actor.role())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
                    Map.of("message", "Only donors can verify donation photos."));
        }

        byte[] bytes;
        try {
            bytes = image.getBytes();
        } catch (IOException e) {
            return ResponseEntity.badRequest().body(
                    Map.of("message", "The photo could not be read. Please try again."));
        }

        ImageVerificationService.VerificationResult result;
        try {
            result = imageService.verify(
                    bytes, image.getOriginalFilename(), actor.email(), captureSource);
        } catch (RuntimeException e) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("verified", false);
            error.put("decision", "ERROR");
            error.put("title", "Verification Error");
            error.put("message", "The server could not finish checking this photo ("
                    + e.getClass().getSimpleName() + "). Please try again; if it keeps happening, "
                    + "check the backend console.");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("verified", result.verified());
        body.put("decision", result.decision());
        body.put("title", result.title());
        body.put("message", result.message());
        body.put("verificationId", result.verificationId());
        body.put("imageSha256", result.imageSha256());
        body.put("heldForReview", result.heldForReview());
        body.put("captureSource", result.captureSource());
        body.put("labels", result.labels());
        body.put("note", "Food image verification confirms the picture contains food. It cannot prove who took the photo, "
                + "that a camera was used, or that the image is not AI-generated.");

        return ResponseEntity
                .status(result.verified() ? HttpStatus.OK : HttpStatus.UNPROCESSABLE_ENTITY)
                .body(body);
    }

    // STEP 2 - create the donation. Only possible with a verificationId from step 1.
    @PostMapping(value = "/with-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> createDonationWithImage(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestParam("donorName") String donorName,
            @RequestParam("donorEmail") String donorEmail,
            @RequestParam("foodName") String foodName,
            @RequestParam("quantity") Integer quantity,
            @RequestParam("location") String location,
            @RequestParam("preparedAt") String preparedAt,
            @RequestParam("expiryTime") String expiryTime,
            @RequestParam("verificationId") Long verificationId,
            @RequestParam(value = "imageSha256", required = false) String imageSha256,
            @RequestParam(value = "pickupLat", required = false) Double pickupLat,
            @RequestParam(value = "pickupLng", required = false) Double pickupLng) {

        // The logged-in donor must be the donor named in the form
        AuthTokenService.AuthenticatedUser actor = authTokenService.requireAuth(authHeader);

        if (!"DONOR".equals(actor.role())
                || donorEmail == null
                || !actor.email().equalsIgnoreCase(donorEmail.trim())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
                    Map.of("message", "You can only add donations for your own donor account."));
        }

        FoodDonation donation = new FoodDonation();
        donation.setDonorName(donorName.trim());
        donation.setDonorEmail(donorEmail.trim());
        donation.setFoodName(foodName.trim());
        donation.setQuantity(quantity);
        donation.setLocation(location.trim());

        if (pickupLat != null && pickupLng != null
                && pickupLat >= -90 && pickupLat <= 90
                && pickupLng >= -180 && pickupLng <= 180) {
            donation.setPickupLat(pickupLat);
            donation.setPickupLng(pickupLng);
        }

        try {
            donation.setPreparedAt(LocalDateTime.parse(preparedAt.trim()));
            donation.setExpiryTime(LocalDateTime.parse(expiryTime.trim()));
        } catch (DateTimeParseException e) {
            return ResponseEntity.badRequest().body(
                    Map.of("message", "Invalid preparation or expiry time."));
        }

        String error = validateDonation(donation);

        if (error != null) {
            return ResponseEntity.badRequest().body(Map.of("message", error));
        }

        // The photo must have passed verification and belong to this donor
        DonationImageCheck check;
        try {
            check = imageService.claimForDonation(verificationId, donation.getDonorEmail(), imageSha256);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }

        boolean held = "UNDER_REVIEW".equals(check.getStatus());

        donation.setStatus("AVAILABLE");
        donation.setImageUrl(ImageVerificationService.publicUrl(check.getStoredFileName()));
        donation.setImageRiskLevel(held ? "HIGH" : ("FLAGGED".equals(check.getStatus()) ? "MEDIUM" : "LOW"));

        FoodDonation saved = service.addDonation(donation, held);

        imageService.linkDonation(check.getId(), saved.getId());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("donationId", saved.getId());
        body.put("status", saved.getStatus());
        body.put("imageRisk", donation.getImageRiskLevel());
        body.put("heldForReview", held);
        body.put("message", held
                ? "Donation received. Your photo needs a quick admin check before NGOs can see it."
                : "Verified food donation submitted successfully! NGOs can now see it.");

        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    // Serve a stored donation photo
    @GetMapping("/images/{fileName:.+}")
    public ResponseEntity<byte[]> getDonationImage(@PathVariable String fileName) {

        Optional<Path> path = imageService.resolveStoredFile(fileName);

        if (path.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        try {
            byte[] bytes = Files.readAllBytes(path.get());
            MediaType type = fileName.endsWith(".png")
                    ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;

            return ResponseEntity.ok()
                    .contentType(type)
                    .header("X-Content-Type-Options", "nosniff")
                    .header("Cache-Control", "private, max-age=3600")
                    .body(bytes);

        } catch (IOException e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping
    public List<FoodDonation> getAllDonations() {
        return service.getAllDonations();
    }

    @GetMapping("/{id}")
    public FoodDonation getDonationById(@PathVariable Long id) {
        return service.getDonationById(id);
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updateDonation(
            @PathVariable Long id,
            @RequestBody FoodDonation donation) {

        String error = validateDonation(donation);

        if (error != null) {
            return ResponseEntity.badRequest().body(error);
        }

        return ResponseEntity.ok(
                service.updateDonation(id, donation));
    }

    @GetMapping("/available")
    public List<FoodDonation> getAvailableDonations() {
        return service.getAvailableDonations();
    }

    @PutMapping("/{id}/cancel")
    public FoodDonation cancelDonation(@PathVariable Long id) {
        return service.cancelDonation(id);
    }
}
