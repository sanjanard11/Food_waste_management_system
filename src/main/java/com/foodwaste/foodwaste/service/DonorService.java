
package com.foodwaste.foodwaste.service;

import com.foodwaste.foodwaste.model.Donor;
import com.foodwaste.foodwaste.repository.DonorRepository;
import com.foodwaste.foodwaste.security.RegistrationSignals;
import com.foodwaste.foodwaste.security.RiskVerdict;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class DonorService {

    private final DonorRepository donorRepository;
    private final UserRiskService userRiskService;
    private final BCryptPasswordEncoder passwordEncoder =
            new BCryptPasswordEncoder();

    public DonorService(DonorRepository donorRepository,
                        UserRiskService userRiskService) {
        this.donorRepository = donorRepository;
        this.userRiskService = userRiskService;
    }

    public Donor register(Donor donor) {
        return register(donor, RegistrationSignals.EMPTY);
    }

    public Donor register(Donor donor, RegistrationSignals signals) {

        String email = donor.getEmail().trim().toLowerCase();

        if (donorRepository.existsByEmail(email)) {
            throw new RuntimeException("Email already registered");
        }

        // Fake-user detection (bots, disposable emails, junk names, mass sign-ups)
        RiskVerdict verdict = userRiskService.assess(
                "DONOR", donor.getDonorName(), email, donor.getPhone(), signals);

        if (verdict.hardBlock()) {
            throw new RuntimeException(
                    "Registration could not be completed. Please try again later.");
        }

        donor.setEmail(email);
        donor.setPassword(passwordEncoder.encode(donor.getPassword()));

        Donor saved = donorRepository.save(donor);

        userRiskService.record("DONOR", saved.getId(), email,
                saved.getDonorName(), saved.getPhone(), signals, verdict);

        return saved;
    }

    public Donor login(String email, String password) {

        Donor donor = donorRepository.findByEmail(
                email.trim().toLowerCase()
        ).orElseThrow(() ->
                new RuntimeException("Invalid email or password"));

        if (!passwordEncoder.matches(password, donor.getPassword())) {
            throw new RuntimeException("Invalid email or password");
        }

        // Accounts held for security review or blocked cannot sign in
        userRiskService.assertLoginAllowed("DONOR", donor.getEmail());

        return donor;
    }
}
