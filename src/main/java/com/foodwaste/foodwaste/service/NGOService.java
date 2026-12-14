
package com.foodwaste.foodwaste.service;

import com.foodwaste.foodwaste.model.NGO;
import com.foodwaste.foodwaste.repository.NGORepository;
import com.foodwaste.foodwaste.security.RegistrationSignals;
import com.foodwaste.foodwaste.security.RiskVerdict;

import org.springframework.stereotype.Service;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;
import java.util.Locale;

@Service
public class NGOService {

    private final NGORepository ngoRepository;
    private final UserRiskService userRiskService;

    private final BCryptPasswordEncoder passwordEncoder =
            new BCryptPasswordEncoder();

    public NGOService(NGORepository ngoRepository,
                      UserRiskService userRiskService) {
        this.ngoRepository = ngoRepository;
        this.userRiskService = userRiskService;
    }

    public NGO registerNGO(NGO ngo) {
        return registerNGO(ngo, RegistrationSignals.EMPTY);
    }

    public NGO registerNGO(NGO ngo, RegistrationSignals signals) {

        if (ngo.getEmail() == null || ngo.getPassword() == null ||
                ngo.getNgoName() == null ||
                ngo.getEmail().trim().isEmpty() ||
                ngo.getPassword().isEmpty() ||
                ngo.getNgoName().trim().isEmpty()) {
            throw new IllegalArgumentException(
                    "Please enter NGO name, email and password."
            );
        }

        String email = ngo.getEmail().trim().toLowerCase(Locale.ROOT);

        if (ngoRepository.existsByEmail(email)) {
            throw new IllegalArgumentException(
                    "This email is already registered."
            );
        }

        // Fake-user detection (bots, disposable emails, junk names, mass sign-ups)
        RiskVerdict verdict = userRiskService.assess(
                "NGO", ngo.getNgoName(), email, ngo.getPhone(), signals);

        if (verdict.hardBlock()) {
            throw new IllegalArgumentException(
                    "Registration could not be completed. Please try again later."
            );
        }

        ngo.setEmail(email);
        ngo.setNgoName(ngo.getNgoName().trim());
        ngo.setPassword(passwordEncoder.encode(ngo.getPassword()));
        ngo.setVerified(false);
        ngo.setRejected(false);

        NGO saved = ngoRepository.save(ngo);

        userRiskService.record("NGO", saved.getId(), email,
                saved.getNgoName(), saved.getPhone(), signals, verdict);

        return saved;
    }

    public NGO loginNGO(String email, String password) {

        if (email == null || password == null ||
                email.trim().isEmpty() || password.isEmpty()) {
            throw new IllegalArgumentException(
                    "Please enter email and password."
            );
        }

        String normalizedEmail =
                email.trim().toLowerCase(Locale.ROOT);

        NGO ngo = ngoRepository.findByEmail(normalizedEmail)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Invalid email or password."
                        )
                );

        if (!passwordEncoder.matches(password, ngo.getPassword())) {
            throw new IllegalArgumentException(
                    "Invalid email or password."
            );
        }

        // Blocked or security-held accounts cannot sign in
        userRiskService.assertLoginAllowed("NGO", ngo.getEmail());

        if (ngo.isRejected()) {
            throw new IllegalStateException(
                    "Your NGO registration was rejected. Please contact the admin."
            );
        }

        if (!ngo.isVerified()) {
            throw new IllegalStateException(
                    "Your NGO account is waiting for admin verification."
            );
        }

        return ngo;
    }

    public List<NGO> getPendingNGOs() {
        return ngoRepository.findByVerifiedFalseAndRejectedFalse();
    }

    public NGO approveNGO(Long id) {

        NGO ngo = ngoRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("NGO not found.")
                );

        if (ngo.isRejected()) {
            throw new IllegalArgumentException(
                    "This NGO has already been rejected."
            );
        }

        ngo.setVerified(true);
        NGO saved = ngoRepository.save(ngo);

        // The admin has reviewed this NGO, so a security hold on it is cleared too
        userRiskService.markApprovedIfHeld("NGO", saved.getEmail(), "admin");

        return saved;
    }

    public NGO rejectNGO(Long id) {

        NGO ngo = ngoRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("NGO not found.")
                );

        if (ngo.isVerified()) {
            throw new IllegalArgumentException(
                    "This NGO is already approved."
            );
        }

        ngo.setRejected(true);
        ngo.setVerified(false);

        return ngoRepository.save(ngo);
    }
}
