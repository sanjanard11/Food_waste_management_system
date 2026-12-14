package com.foodwaste.foodwaste.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * One row per uploaded donation photo (fake image detection).
 * status: CLEAR | FLAGGED (medium) | UNDER_REVIEW (high, donation held) | APPROVED | REJECTED
 */
@Entity
@Table(name = "donation_image_checks",
        indexes = {
                @Index(name = "idx_img_sha", columnList = "sha256"),
                @Index(name = "idx_img_donor", columnList = "donor_email")
        })
public class DonationImageCheck {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "donation_id")
    private Long donationId;

    @Column(name = "donor_email", nullable = false)
    private String donorEmail;

    @Column(name = "original_file_name")
    private String originalFileName;

    @Column(name = "stored_file_name", nullable = false)
    private String storedFileName;

    @Column(length = 64, nullable = false)
    private String sha256;

    /** 64-bit perceptual hash as 16 hex characters (null for blank images). */
    @Column(name = "d_hash", length = 16)
    private String dHash;

    private int width;
    private int height;

    @Column(name = "size_bytes")
    private long sizeBytes;

    @Column(name = "has_exif")
    private boolean hasExif;

    @Column(name = "risk_score")
    private int riskScore;

    @Column(name = "risk_level", length = 10)
    private String riskLevel;

    @Column(length = 1000)
    private String flags;

    @Column(length = 20)
    private String status = "CLEAR";

    /** CAMERA (live capture, reported by the browser) or GALLERY (file upload). */
    @Column(name = "capture_source", length = 10)
    private String captureSource;

    /** What Google Vision saw, e.g. "Food 97%, Dish 95%". */
    @Column(name = "vision_summary", length = 600)
    private String visionSummary;

    @Column(name = "created_at")
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "reviewed_by")
    private String reviewedBy;

    public DonationImageCheck() {
    }

    public Long getId() { return id; }
    public Long getDonationId() { return donationId; }
    public void setDonationId(Long donationId) { this.donationId = donationId; }
    public String getDonorEmail() { return donorEmail; }
    public void setDonorEmail(String donorEmail) { this.donorEmail = donorEmail; }
    public String getOriginalFileName() { return originalFileName; }
    public void setOriginalFileName(String originalFileName) { this.originalFileName = originalFileName; }
    public String getStoredFileName() { return storedFileName; }
    public void setStoredFileName(String storedFileName) { this.storedFileName = storedFileName; }
    public String getSha256() { return sha256; }
    public void setSha256(String sha256) { this.sha256 = sha256; }
    public String getDHash() { return dHash; }
    public void setDHash(String dHash) { this.dHash = dHash; }
    public int getWidth() { return width; }
    public void setWidth(int width) { this.width = width; }
    public int getHeight() { return height; }
    public void setHeight(int height) { this.height = height; }
    public long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }
    public boolean isHasExif() { return hasExif; }
    public void setHasExif(boolean hasExif) { this.hasExif = hasExif; }
    public int getRiskScore() { return riskScore; }
    public void setRiskScore(int riskScore) { this.riskScore = riskScore; }
    public String getRiskLevel() { return riskLevel; }
    public void setRiskLevel(String riskLevel) { this.riskLevel = riskLevel; }
    public String getFlags() { return flags; }
    public void setFlags(String flags) { this.flags = flags; }
    public String getCaptureSource() { return captureSource; }
    public void setCaptureSource(String captureSource) { this.captureSource = captureSource; }
    public String getVisionSummary() { return visionSummary; }
    public void setVisionSummary(String visionSummary) { this.visionSummary = visionSummary; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(LocalDateTime reviewedAt) { this.reviewedAt = reviewedAt; }
    public String getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(String reviewedBy) { this.reviewedBy = reviewedBy; }
}
