
package com.foodwaste.foodwaste.controller;

import com.foodwaste.foodwaste.model.Donor;
import com.foodwaste.foodwaste.model.UserRiskProfile;
import com.foodwaste.foodwaste.security.RegistrationSignals;
import com.foodwaste.foodwaste.service.AuthTokenService;
import com.foodwaste.foodwaste.service.DonorService;
import com.foodwaste.foodwaste.service.UserRiskService;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/donors")
@CrossOrigin(origins = "*")
public class DonorController {

    private final DonorService donorService;
    private final AuthTokenService authTokenService;
    private final UserRiskService userRiskService;

    public DonorController(DonorService donorService,
                           AuthTokenService authTokenService,
                           UserRiskService userRiskService) {
        this.donorService = donorService;
        this.authTokenService = authTokenService;
        this.userRiskService = userRiskService;
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(
            @RequestBody Donor donor,
            HttpServletRequest request,
            @RequestHeader(value = "X-FS-Hp", required = false) String honeypot,
            @RequestHeader(value = "X-FS-Form-Time", required = false) String formTime) {

        return doRegister(donor, RegistrationSignals.from(
                request == null ? null : request.getRemoteAddr(), honeypot, formTime));
    }

    // Plain Java call (used by tests / internal code): no HTTP signals available
    public ResponseEntity<?> register(Donor donor) {
        return doRegister(donor, RegistrationSignals.EMPTY);
    }

    private ResponseEntity<?> doRegister(Donor donor, RegistrationSignals signals) {
        try {
            Donor savedDonor = donorService.register(donor, signals);

            String accountStatus = userRiskService.find("DONOR", savedDonor.getEmail())
                    .map(UserRiskProfile::getStatus).orElse("CLEAR");
            boolean held = "UNDER_REVIEW".equals(accountStatus);

            Map<String, Object> response = new HashMap<>();
            response.put("message", held
                    ? "Account created, but it is held for a security check. You can sign in once the admin approves it."
                    : "Donor registered successfully");
            response.put("accountStatus", accountStatus);
            response.put("reviewRequired", held);
            response.put("donorId", savedDonor.getId());
            response.put("donorName", savedDonor.getDonorName());
            response.put("email", savedDonor.getEmail());

            return ResponseEntity.status(HttpStatus.CREATED).body(response);

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> request) {
        try {
            Donor donor = donorService.login(
                    request.get("email"),
                    request.get("password")
            );

            Map<String, Object> response = new HashMap<>();
            response.put("message", "Login successful");
            response.put("donorId", donor.getId());
            response.put("donorName", donor.getDonorName());
            response.put("email", donor.getEmail());
            response.put("authToken", authTokenService.generateToken(
                    "DONOR",
                    donor.getId(),
                    donor.getEmail()
            ));

            return ResponseEntity.ok(response);

        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", e.getMessage()));
        }
    }
}
