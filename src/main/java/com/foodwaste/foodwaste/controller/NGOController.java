
package com.foodwaste.foodwaste.controller;

import com.foodwaste.foodwaste.model.NGO;
import com.foodwaste.foodwaste.model.UserRiskProfile;
import com.foodwaste.foodwaste.security.RegistrationSignals;
import com.foodwaste.foodwaste.service.AuthTokenService;
import com.foodwaste.foodwaste.service.NGOService;
import com.foodwaste.foodwaste.service.UserRiskService;
import com.foodwaste.foodwaste.repository.NGORepository;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ngos")
@CrossOrigin(origins = "*")
public class NGOController {

    private final NGOService ngoService;
    private final NGORepository ngoRepository;
    private final AuthTokenService authTokenService;
    private final UserRiskService userRiskService;

    public NGOController(
            NGOService ngoService,
            NGORepository ngoRepository,
            AuthTokenService authTokenService,
            UserRiskService userRiskService) {
        this.ngoService = ngoService;
        this.ngoRepository = ngoRepository;
        this.authTokenService = authTokenService;
        this.userRiskService = userRiskService;
    }

    // NGO Registration
    @PostMapping("/register")
    public ResponseEntity<?> registerNGO(
            @RequestBody NGO ngo,
            HttpServletRequest request,
            @RequestHeader(value = "X-FS-Hp", required = false) String honeypot,
            @RequestHeader(value = "X-FS-Form-Time", required = false) String formTime) {

        return doRegisterNGO(ngo, RegistrationSignals.from(
                request == null ? null : request.getRemoteAddr(), honeypot, formTime));
    }

    // Plain Java call (used by tests / internal code): no HTTP signals available
    public ResponseEntity<?> registerNGO(NGO ngo) {
        return doRegisterNGO(ngo, RegistrationSignals.EMPTY);
    }

    private ResponseEntity<?> doRegisterNGO(NGO ngo, RegistrationSignals signals) {
        try {
            NGO savedNGO = ngoService.registerNGO(ngo, signals);

            String accountStatus = userRiskService.find("NGO", savedNGO.getEmail())
                    .map(UserRiskProfile::getStatus).orElse("CLEAR");

            return ResponseEntity.status(HttpStatus.CREATED).body(
                Map.of(
                    "message", "NGO registered successfully!",
                    "ngoId", savedNGO.getId(),
                    "ngoName", savedNGO.getNgoName(),
                    "email", savedNGO.getEmail(),
                    "verified", savedNGO.isVerified(),
                    "accountStatus", accountStatus
                )
            );

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(
                Map.of("message", e.getMessage())
            );
        }
    }

    // NGO Login
    @PostMapping("/login")
    public ResponseEntity<?> loginNGO(
            @RequestBody Map<String, String> loginData) {
        try {
            NGO ngo = ngoService.loginNGO(
                    loginData.get("email"),
                    loginData.get("password")
            );

            String token = authTokenService.generateToken(
                    "NGO",
                    ngo.getId(),
                    ngo.getEmail()
            );

            return ResponseEntity.ok(
                Map.of(
                    "message", "NGO login successful!",
                    "ngoId", ngo.getId(),
                    "ngoName", ngo.getNgoName(),
                    "email", ngo.getEmail(),
                    "verified", ngo.isVerified(),
                    "authToken", token
                )
            );

        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(
                Map.of("message", e.getMessage())
            );
        }
    }

    // Save Firebase device token
    @PutMapping("/{id}/fcm-token")
    public ResponseEntity<?> saveFCMToken(
            @PathVariable Long id,
            @RequestBody Map<String, String> tokenData) {

        try {
            NGO ngo = ngoRepository.findById(id)
                    .orElseThrow(() ->
                            new IllegalArgumentException("NGO not found"));

            if (!ngo.isVerified()) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
                    Map.of("message",
                            "Only verified NGOs can register for notifications")
                );
            }

            String fcmToken = tokenData.get("fcmToken");

            if (fcmToken == null || fcmToken.isBlank()) {
                return ResponseEntity.badRequest().body(
                    Map.of("message", "Firebase token is required")
                );
            }

            ngo.setFcmToken(fcmToken);
            ngoRepository.save(ngo);

            return ResponseEntity.ok(
                Map.of("message",
                        "Firebase notification token saved successfully!")
            );

        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(
                Map.of("message", e.getMessage())
            );
        }
    }

    // Display pending NGOs in Admin website
    @GetMapping("/pending")
    public ResponseEntity<?> getPendingNGOs() {
        List<Map<String, Object>> result =
                ngoService.getPendingNGOs().stream()
                .map(ngo -> {
                    Map<String, Object> view = new java.util.LinkedHashMap<>();
                    view.put("id", ngo.getId());
                    view.put("ngoName", ngo.getNgoName());
                    view.put("email", ngo.getEmail());

                    // fake-user check result for the admin
                    UserRiskProfile risk = userRiskService
                            .find("NGO", ngo.getEmail()).orElse(null);
                    view.put("riskScore", risk == null ? 0 : risk.getRiskScore());
                    view.put("riskLevel", risk == null || risk.getRiskLevel() == null
                            ? "LOW" : risk.getRiskLevel());
                    view.put("riskFlags", risk == null
                            ? java.util.List.of()
                            : UserRiskService.splitFlags(risk.getFlags()));
                    return view;
                })
                .toList();

        return ResponseEntity.ok(result);
    }

    // Approve NGO
    @PutMapping("/{id}/verify")
    public ResponseEntity<?> approveNGO(@PathVariable Long id) {
        try {
            NGO ngo = ngoService.approveNGO(id);

            return ResponseEntity.ok(
                Map.of(
                    "message", "NGO approved successfully!",
                    "ngoId", ngo.getId(),
                    "ngoName", ngo.getNgoName(),
                    "verified", ngo.isVerified()
                )
            );

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(
                Map.of("message", e.getMessage())
            );
        }
    }

    // Reject NGO
    @PutMapping("/{id}/reject")
    public ResponseEntity<?> rejectNGO(@PathVariable Long id) {
        try {
            NGO ngo = ngoService.rejectNGO(id);

            return ResponseEntity.ok(
                Map.of(
                    "message", "NGO rejected successfully!",
                    "ngoId", ngo.getId(),
                    "ngoName", ngo.getNgoName(),
                    "rejected", ngo.isRejected()
                )
            );

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(
                Map.of("message", e.getMessage())
            );
        }
    }
}
