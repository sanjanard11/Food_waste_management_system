package com.foodwaste.foodwaste.service;

import com.foodwaste.foodwaste.model.UserRiskProfile;
import com.foodwaste.foodwaste.repository.UserRiskProfileRepository;
import com.foodwaste.foodwaste.security.RegistrationSignals;
import com.foodwaste.foodwaste.security.RiskVerdict;
import com.foodwaste.foodwaste.security.UserRiskRules;

import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Fake-user detection: scores registrations, remembers the result, blocks login of held accounts. */
@Service
public class UserRiskService {

    private final UserRiskProfileRepository repository;

    public UserRiskService(UserRiskProfileRepository repository) {
        this.repository = repository;
    }

    /** Score a registration BEFORE the account is saved. */
    public RiskVerdict assess(String role, String name, String email, String phone,
                              RegistrationSignals signals) {

        RegistrationSignals sig = signals == null ? RegistrationSignals.EMPTY : signals;

        int lastHour = 0;
        int last24h = 0;
        if (!sig.isLoopbackIp()) {
            LocalDateTime now = LocalDateTime.now();
            lastHour = (int) repository.countByRegistrationIpAndCreatedAtAfter(sig.ip(), now.minusHours(1));
            last24h = (int) repository.countByRegistrationIpAndCreatedAtAfter(sig.ip(), now.minusHours(24));
        }

        String normalizedPhone = UserRiskRules.normalizePhone(phone);
        boolean phoneUsed = !normalizedPhone.isEmpty() && repository.existsByPhone(normalizedPhone);

        return UserRiskRules.evaluate(new UserRiskRules.Signals(
                role, name, email, phone,
                sig.honeypotFilled(), sig.formMillis(),
                lastHour, last24h, phoneUsed));
    }

    /** Save the trust record AFTER the account exists. */
    public UserRiskProfile record(String role, Long userId, String email, String name,
                                  String phone, RegistrationSignals signals, RiskVerdict verdict) {

        UserRiskProfile p = new UserRiskProfile();
        p.setRole(role.toUpperCase(Locale.ROOT));
        p.setUserId(userId);
        p.setEmail(email.trim().toLowerCase(Locale.ROOT));
        p.setDisplayName(name);
        String normalizedPhone = UserRiskRules.normalizePhone(phone);
        p.setPhone(normalizedPhone.isEmpty() ? null : normalizedPhone);
        p.setRegistrationIp(signals == null ? null : signals.ip());
        p.setRiskScore(verdict.score());
        p.setRiskLevel(verdict.level());
        p.setFlags(verdict.flagsText());
        p.setStatus(verdict.isHigh() ? "UNDER_REVIEW" : (verdict.isMedium() ? "FLAGGED" : "CLEAR"));
        return repository.save(p);
    }

    /** Called by login: accounts held for review or blocked cannot sign in. */
    public void assertLoginAllowed(String role, String email) {
        if (email == null) {
            return;
        }
        Optional<UserRiskProfile> profile =
                repository.findFirstByRoleAndEmailIgnoreCaseOrderByIdDesc(role, email.trim());
        if (profile.isEmpty()) {
            return; // accounts created before this feature are not affected
        }
        String status = profile.get().getStatus();
        if ("BLOCKED".equals(status)) {
            throw new IllegalStateException(
                    "This account has been blocked by the admin. Please contact support.");
        }
        if ("UNDER_REVIEW".equals(status)) {
            throw new IllegalStateException(
                    "Your account is under security review by the admin. You can sign in after it is approved.");
        }
    }

    public Optional<UserRiskProfile> find(String role, String email) {
        if (email == null) {
            return Optional.empty();
        }
        return repository.findFirstByRoleAndEmailIgnoreCaseOrderByIdDesc(role, email.trim());
    }

    public List<UserRiskProfile> reviewQueue() {
        return repository.findByStatusInOrderByRiskScoreDescCreatedAtDesc(
                List.of("UNDER_REVIEW", "FLAGGED"));
    }

    public List<UserRiskProfile> blockedUsers() {
        return repository.findByStatusInOrderByRiskScoreDescCreatedAtDesc(List.of("BLOCKED"));
    }

    public UserRiskProfile approve(Long id, String adminEmail) {
        return review(id, "APPROVED", adminEmail);
    }

    public UserRiskProfile block(Long id, String adminEmail) {
        return review(id, "BLOCKED", adminEmail);
    }

    private UserRiskProfile review(Long id, String status, String adminEmail) {
        UserRiskProfile p = repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Risk record not found."));
        p.setStatus(status);
        p.setReviewedAt(LocalDateTime.now());
        p.setReviewedBy(adminEmail);
        return repository.save(p);
    }

    /** When the admin verifies an NGO, any pending security hold on that NGO is cleared too. */
    public void markApprovedIfHeld(String role, String email, String adminLabel) {
        find(role, email).ifPresent(p -> {
            if ("UNDER_REVIEW".equals(p.getStatus()) || "FLAGGED".equals(p.getStatus())) {
                p.setStatus("APPROVED");
                p.setReviewedAt(LocalDateTime.now());
                p.setReviewedBy(adminLabel);
                repository.save(p);
            }
        });
    }

    /** Escalate a donor automatically (e.g. after repeated fake photos). */
    public void escalate(String role, String email, String reason) {
        find(role, email).ifPresent(p -> {
            if ("BLOCKED".equals(p.getStatus()) || "UNDER_REVIEW".equals(p.getStatus())) {
                return;
            }
            p.setStatus("UNDER_REVIEW");
            p.setRiskScore(Math.max(p.getRiskScore(), UserRiskRules.HIGH_AT));
            p.setRiskLevel("HIGH");
            String flags = (p.getFlags() == null || p.getFlags().isBlank())
                    ? reason : p.getFlags() + " | " + reason;
            p.setFlags(flags.length() > 950 ? flags.substring(0, 950) : flags);
            repository.save(p);
        });
    }

    public Map<String, Object> toView(UserRiskProfile p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("role", p.getRole());
        m.put("userId", p.getUserId());
        m.put("email", p.getEmail());
        m.put("name", p.getDisplayName());
        m.put("phone", p.getPhone());
        m.put("riskScore", p.getRiskScore());
        m.put("riskLevel", p.getRiskLevel());
        m.put("flags", splitFlags(p.getFlags()));
        m.put("status", p.getStatus());
        m.put("registeredAt", p.getCreatedAt() == null ? null : p.getCreatedAt().toString());
        return m;
    }

    public static List<String> splitFlags(String flags) {
        if (flags == null || flags.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(flags.split("\\s\\|\\s")).map(String::trim)
                .filter(s -> !s.isEmpty()).toList();
    }

    public long countByStatus(String status) {
        return repository.countByStatus(status);
    }
}
