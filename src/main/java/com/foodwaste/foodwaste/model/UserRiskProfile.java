package com.foodwaste.foodwaste.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Trust record created for every Donor / NGO registration (fake user detection).
 * status: CLEAR (low risk) | FLAGGED (medium, admin should look) |
 *         UNDER_REVIEW (high, login blocked) | APPROVED (admin cleared) | BLOCKED (admin banned)
 */
@Entity
@Table(name = "user_risk_profiles",
        indexes = {
                @Index(name = "idx_risk_email", columnList = "email"),
                @Index(name = "idx_risk_ip", columnList = "registration_ip")
        })
public class UserRiskProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_role", nullable = false, length = 20)
    private String role;

    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false)
    private String email;

    @Column(name = "display_name")
    private String displayName;

    @Column(length = 30)
    private String phone;

    @Column(name = "registration_ip", length = 64)
    private String registrationIp;

    @Column(name = "risk_score")
    private int riskScore;

    @Column(name = "risk_level", length = 10)
    private String riskLevel;

    @Column(length = 1000)
    private String flags;

    @Column(length = 20)
    private String status = "CLEAR";

    @Column(name = "created_at")
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "reviewed_by")
    private String reviewedBy;

    public UserRiskProfile() {
    }

    public Long getId() { return id; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getRegistrationIp() { return registrationIp; }
    public void setRegistrationIp(String registrationIp) { this.registrationIp = registrationIp; }
    public int getRiskScore() { return riskScore; }
    public void setRiskScore(int riskScore) { this.riskScore = riskScore; }
    public String getRiskLevel() { return riskLevel; }
    public void setRiskLevel(String riskLevel) { this.riskLevel = riskLevel; }
    public String getFlags() { return flags; }
    public void setFlags(String flags) { this.flags = flags; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(LocalDateTime reviewedAt) { this.reviewedAt = reviewedAt; }
    public String getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(String reviewedBy) { this.reviewedBy = reviewedBy; }
}
