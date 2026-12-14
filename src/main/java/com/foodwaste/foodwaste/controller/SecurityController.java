package com.foodwaste.foodwaste.controller;

import com.foodwaste.foodwaste.model.DonationImageCheck;
import com.foodwaste.foodwaste.model.FoodDonation;
import com.foodwaste.foodwaste.model.UserRiskProfile;
import com.foodwaste.foodwaste.repository.FoodDonationRepository;
import com.foodwaste.foodwaste.service.AuthTokenService;
import com.foodwaste.foodwaste.service.FoodDonationService;
import com.foodwaste.foodwaste.service.ImageVerificationService;
import com.foodwaste.foodwaste.service.UserRiskService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Trust & Safety Center API - ADMIN ONLY.
 * Fake-user review queue + fake-photo review queue.
 */
@RestController
@RequestMapping("/api/security")
@CrossOrigin(origins = "*")
public class SecurityController {

    private static final int REJECTED_PHOTOS_BEFORE_ACCOUNT_HOLD = 3;

    private final AuthTokenService authTokenService;
    private final UserRiskService userRiskService;
    private final ImageVerificationService imageService;
    private final FoodDonationService donationService;
    private final FoodDonationRepository donationRepository;

    public SecurityController(
            AuthTokenService authTokenService,
            UserRiskService userRiskService,
            ImageVerificationService imageService,
            FoodDonationService donationService,
            FoodDonationRepository donationRepository) {
        this.authTokenService = authTokenService;
        this.userRiskService = userRiskService;
        this.imageService = imageService;
        this.donationService = donationService;
        this.donationRepository = donationRepository;
    }

    private AuthTokenService.AuthenticatedUser requireAdmin(String authHeader) {
        AuthTokenService.AuthenticatedUser user = authTokenService.requireAuth(authHeader);
        if (!"ADMIN".equals(user.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only admins can use the Trust & Safety Center.");
        }
        return user;
    }

    // ---------------------------------------------------------------- summary

    @GetMapping("/summary")
    public ResponseEntity<Map<String, Object>> summary(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        requireAdmin(authHeader);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("usersUnderReview", userRiskService.countByStatus("UNDER_REVIEW"));
        m.put("usersFlagged", userRiskService.countByStatus("FLAGGED"));
        m.put("usersBlocked", userRiskService.countByStatus("BLOCKED"));
        m.put("photosUnderReview", imageService.countByStatus("UNDER_REVIEW"));
        m.put("photosFlagged", imageService.countByStatus("FLAGGED"));
        m.put("photosRejected", imageService.countByStatus("REJECTED"));
        return ResponseEntity.ok(m);
    }

    // ---------------------------------------------------------------- fake users

    @GetMapping("/users/review-queue")
    public ResponseEntity<List<Map<String, Object>>> userQueue(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        requireAdmin(authHeader);
        return ResponseEntity.ok(
                userRiskService.reviewQueue().stream().map(userRiskService::toView).toList());
    }

    @PutMapping("/users/{id}/approve")
    public ResponseEntity<?> approveUser(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id) {
        AuthTokenService.AuthenticatedUser admin = requireAdmin(authHeader);
        try {
            UserRiskProfile p = userRiskService.approve(id, admin.email());
            return ResponseEntity.ok(Map.of("message", "Account approved.", "status", p.getStatus()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/users/{id}/block")
    public ResponseEntity<?> blockUser(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id) {
        AuthTokenService.AuthenticatedUser admin = requireAdmin(authHeader);
        try {
            UserRiskProfile p = userRiskService.block(id, admin.email());
            return ResponseEntity.ok(Map.of("message", "Account blocked.", "status", p.getStatus()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }

    // ---------------------------------------------------------------- fake photos

    @GetMapping("/images/review-queue")
    public ResponseEntity<List<Map<String, Object>>> imageQueue(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        requireAdmin(authHeader);

        List<Map<String, Object>> rows = imageService.reviewQueue().stream().map(check -> {
            FoodDonation donation = check.getDonationId() == null
                    ? null : donationRepository.findById(check.getDonationId()).orElse(null);
            return imageService.toView(
                    check,
                    donation == null ? null : donation.getFoodName(),
                    donation == null ? null : donation.getStatus());
        }).toList();

        return ResponseEntity.ok(rows);
    }

    @PutMapping("/images/{id}/approve")
    public ResponseEntity<?> approveImage(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id) {
        AuthTokenService.AuthenticatedUser admin = requireAdmin(authHeader);
        try {
            DonationImageCheck check = imageService.approve(id, admin.email());

            // photo accepted -> publish the held donation and notify NGOs
            if (check.getDonationId() != null) {
                donationService.releaseHeldDonation(check.getDonationId());
            }
            return ResponseEntity.ok(Map.of("message", "Photo approved. Donation is now visible to NGOs."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/images/{id}/reject")
    public ResponseEntity<?> rejectImage(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id) {
        AuthTokenService.AuthenticatedUser admin = requireAdmin(authHeader);
        try {
            DonationImageCheck check = imageService.reject(id, admin.email());

            if (check.getDonationId() != null) {
                donationService.rejectHeldDonation(check.getDonationId());
            }

            // repeat offenders: hold the donor account for review
            String note = "";
            if (imageService.rejectedCountFor(check.getDonorEmail()) >= REJECTED_PHOTOS_BEFORE_ACCOUNT_HOLD) {
                userRiskService.escalate("DONOR", check.getDonorEmail(),
                        "Repeated fake/suspicious donation photos rejected by admin");
                note = " This donor now has " + REJECTED_PHOTOS_BEFORE_ACCOUNT_HOLD
                        + "+ rejected photos, so the account was put under review.";
            }
            return ResponseEntity.ok(Map.of("message", "Photo rejected. Donation removed." + note));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }
}
