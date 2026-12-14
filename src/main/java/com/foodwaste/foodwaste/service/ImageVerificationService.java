package com.foodwaste.foodwaste.service;

import com.foodwaste.foodwaste.model.DonationImageCheck;
import com.foodwaste.foodwaste.repository.DonationImageCheckRepository;
import com.foodwaste.foodwaste.security.FoodLabelAnalyzer;
import com.foodwaste.foodwaste.security.ImageForensics;
import com.foodwaste.foodwaste.security.ImageForensics.ImageFacts;
import com.foodwaste.foodwaste.security.ImageRiskScorer;
import com.foodwaste.foodwaste.security.RiskVerdict;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Food image verification, in this order:
 *   1. file checks            (real JPEG/PNG, size, readable)
 *   2. duplicate detection    (SHA-256 + perceptual hash vs every earlier donation photo)
 *   3. Google Cloud Vision    (is there FOOD in the picture? screenshot/document? found online?)
 *   4. local risk scoring     (edited / AI-metadata / blank / blurry ...)
 * Only photos that pass can be attached to a donation.
 *
 * Honest limits: Vision proves "this picture contains food". It cannot prove who took the photo,
 * that a camera was used, or that the image is not AI-generated. The CAMERA/GALLERY flag is
 * reported by the browser and is recorded for the admin, not trusted as proof.
 */
@Service
public class ImageVerificationService {

    /** Result sent back to the donor page. */
    public record VerificationResult(
            boolean verified,
            String decision,
            String title,
            String message,
            Long verificationId,
            boolean heldForReview,
            String captureSource,
            List<String> labels,
            String riskLevel,
            String imageSha256) {
    }

    private static final Pattern SAFE_NAME = Pattern.compile("^[a-f0-9\\-]{36}\\.(jpg|png)$");
    private static final Set<String> REJECTED_STATES = Set.of("AUTO_REJECTED", "REJECTED");
    private static final Set<String> USABLE_STATES = Set.of("VERIFIED", "FLAGGED");
    private static final long VERIFICATION_VALID_MINUTES = 60;

    private final DonationImageCheckRepository repository;
    private final GoogleVisionClient vision;
    private final LocalFoodClassifier localClassifier;
    private final Path root;
    private final double minFoodConfidence;
    private final boolean fallbackToReview;

    public ImageVerificationService(
            DonationImageCheckRepository repository,
            GoogleVisionClient vision,
            LocalFoodClassifier localClassifier,
            @Value("${foodsync.uploads.dir:uploads/donation-images}") String uploadDir,
            @Value("${foodsync.vision.min-food-confidence:0.50}") double minFoodConfidence,
            @Value("${foodsync.vision.fallback:review}") String fallback) {
        this.repository = repository;
        this.vision = vision;
        this.localClassifier = localClassifier;
        this.root = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.minFoodConfidence = minFoodConfidence;
        this.fallbackToReview = !"block".equalsIgnoreCase(fallback);
    }

    // ------------------------------------------------------------------ verify

    @Transactional
    public VerificationResult verify(byte[] data, String originalName, String donorEmail, String captureSourceRaw) {

        String source = "CAMERA".equalsIgnoreCase(captureSourceRaw) ? "CAMERA" : "GALLERY";
        String email = donorEmail == null ? "" : donorEmail.trim().toLowerCase(Locale.ROOT);

        // 1. file checks -----------------------------------------------------
        ImageFacts facts = ImageForensics.inspect(data);
        if (!facts.valid()) {
            return rejected("REJECTED_INVALID", "Image Verification Failed", facts.problem(), source, List.of());
        }
        if (facts.isFlat()) {
            persist(data, originalName, email, facts, source,
                    100, "HIGH", "Blank or solid-color image (no food visible)", "AUTO_REJECTED", "Blank / flat image");
            return rejected("REJECTED_BLANK", "Food Not Detected!",
                    "Please upload a clear image of the actual food item.", source, List.of());
        }

        // 2. duplicates ------------------------------------------------------
        // Only photos that were really SUBMITTED with a donation count. A photo that was merely
        // verified (or retaken) earlier but never submitted must not block the donor.
        boolean exactDuplicate = false;
        boolean nearOtherReject = false;
        Long nearOtherFlag = null;
        boolean nearSame = false;

        for (DonationImageCheck c : repository.findBySha256(facts.sha256())) {
            if (c.getDonationId() != null && !REJECTED_STATES.contains(c.getStatus())) {
                exactDuplicate = true;
            }
        }

        if (!exactDuplicate && !facts.isFlat()) {
            for (DonationImageCheck c : repository.findAll()) {
                if (c.getDonationId() == null || c.getDHash() == null
                        || REJECTED_STATES.contains(c.getStatus())) {
                    continue;
                }
                int distance = ImageForensics.hamming(facts.dHash(), ImageForensics.hexToHash(c.getDHash()));
                boolean sameDonor = c.getDonorEmail().equalsIgnoreCase(email);

                if (sameDonor) {
                    if (distance <= ImageRiskScorer.NEAR_DUPLICATE_MAX_DISTANCE) {
                        nearSame = true;                      // same donor, similar dish: only a note
                    }
                } else if (distance <= ImageRiskScorer.NEAR_DUPLICATE_REJECT_DISTANCE
                        && !"CAMERA".equals(source)) {
                    nearOtherReject = true;                   // gallery file that is a re-saved copy
                } else if (distance <= ImageRiskScorer.NEAR_DUPLICATE_MAX_DISTANCE && nearOtherFlag == null) {
                    nearOtherFlag = c.getDonationId();        // looks similar: admin is told, not rejected
                }
            }
        }

        if (exactDuplicate || nearOtherReject) {
            persist(data, originalName, email, facts, source,
                    100, "HIGH", "Duplicate of an earlier donation photo", "AUTO_REJECTED", null);
            return rejected("REJECTED_DUPLICATE", "Duplicate Image Detected",
                    "This photo matches an image that was already submitted for a donation. "
                            + "Please take a new photo of the food you are donating.", source, List.of());
        }

        // 3. Food image recognition: local MobileCLIP classifier (primary) + Google Cloud Vision
        LocalFoodClassifier.ClassificationResult local = localClassifier.classify(data);
        if (!local.available()) {
            return rejected("UNAVAILABLE", "Image Verification Unavailable!",
                    "Please try again. Your image has not been approved. (" + local.reason() + ")",
                    source, List.of());
        }

        List<String> shownLabels = local.labels();
        String visionSummary = "Local AI (" + Math.round(local.foodProbability() * 100) + "% food): "
                + String.join(", ", local.labels());
        if (visionSummary.length() > 590) {
            visionSummary = visionSummary.substring(0, 590);
        }

        if (!local.isFood()) {
            persist(data, originalName, email, facts, source, 100, "HIGH",
                    local.reason(), "AUTO_REJECTED", visionSummary);
            return switch (local.category()) {
                case "NOT_FOOD_PERSON" -> rejected("REJECTED_PERSON", "Invalid Image!",
                        "Person photographs are not accepted. Please upload an actual food image.",
                        source, shownLabels);
                case "NOT_FOOD_DOCUMENT" -> rejected("REJECTED_DOCUMENT", "Invalid Image!",
                        "Documents, certificates and screenshots are not accepted. Please capture or upload a genuine food photograph.",
                        source, shownLabels);
                case "NOT_FOOD_BLANK" -> rejected("REJECTED_BLANK", "Food Not Detected!",
                        "Please upload a clear image of the actual food item.",
                        source, shownLabels);
                default -> rejected("REJECTED_NOT_FOOD", "Food Not Detected!",
                        "Please upload a clear image of the actual food item.",
                        source, shownLabels);
            };
        }

        List<String> notes = new ArrayList<>();
        notes.add("Local AI recognised food ("
                + Math.round(local.foodProbability() * 100) + "% confidence)");

        // Google Cloud Vision verification: if enabled and unavailable, never approve as fallback
        GoogleVisionClient.VisionResult vr = vision.analyze(data);
        if (vision.isEnabled() && !vr.available()) {
            return rejected("UNAVAILABLE", "Image Verification Unavailable!",
                    "Please try again. Your image has not been approved.",
                    source, shownLabels);
        }
        if (vr.available()) {
            FoodLabelAnalyzer.Analysis a = FoodLabelAnalyzer.analyze(
                    vr.labels(), vr.fullMatchingImages(), minFoodConfidence);
            if (!a.topLabels().isEmpty()) {
                shownLabels = a.topLabels();
                visionSummary = String.join(", ", a.topLabels());
                if (visionSummary.length() > 590) {
                    visionSummary = visionSummary.substring(0, 590);
                }
            }

            switch (a.decision()) {
                case NOT_FOOD_PERSON -> {
                    persist(data, originalName, email, facts, source, 100, "HIGH",
                            "Person-only photograph without clear food", "AUTO_REJECTED", visionSummary);
                    return rejected("REJECTED_PERSON", "Invalid Image!",
                            "Person photographs are not accepted. Please upload an actual food image.",
                            source, shownLabels);
                }
                case NOT_FOOD_DOCUMENT -> {
                    persist(data, originalName, email, facts, source, 100, "HIGH",
                            "Looks like a screenshot, certificate or document", "AUTO_REJECTED", visionSummary);
                    return rejected("REJECTED_DOCUMENT", "Invalid Image!",
                            "Documents, certificates and screenshots are not accepted. Please capture or upload a genuine food photograph.",
                            source, shownLabels);
                }
                case NOT_FOOD_OTHER, FOOD_UNCERTAIN -> {
                    persist(data, originalName, email, facts, source, 100, "HIGH",
                            "No confident food recognised in the image", "AUTO_REJECTED", visionSummary);
                    return rejected("REJECTED_NOT_FOOD", "Food Not Detected!",
                            "Please upload a clear image of the actual food item.",
                            source, shownLabels);
                }
                case FOUND_ONLINE -> {
                    persist(data, originalName, email, facts, source, 100, "HIGH",
                            "Exact image found on the internet", "AUTO_REJECTED", visionSummary);
                    return rejected("REJECTED_ONLINE", "Invalid Image!",
                            "This exact image was found online. Please capture a fresh photograph of your actual food item.",
                            source, shownLabels);
                }
                case FOOD_VERIFIED -> notes.add("Google Vision verified food labels");
            }
            if (vr.pagesWithMatchingImages() > 0) {
                notes.add("Similar images appear on " + vr.pagesWithMatchingImages() + " web page(s)");
            }
        }

        // 4. local risk scoring ----------------------------------------------
        int prior = (int) repository.countByDonorEmailIgnoreCaseAndStatus(email, "REJECTED");
        RiskVerdict risk = ImageRiskScorer.score(facts,
                new ImageRiskScorer.Duplicates(null, false, nearOtherFlag, nearSame, prior),
                "CAMERA".equals(source));

        List<String> allFlags = new ArrayList<>();
        allFlags.addAll(risk.flags());
        if (vr.available() && vr.pagesWithMatchingImages() > 0) {
            allFlags.add(notes.get(notes.size() - 1));
        }

        if (risk.isHigh()) {
            persist(data, originalName, email, facts, source, risk.score(), "HIGH",
                    String.join(" | ", allFlags), "REJECTED", visionSummary);
            return rejected("REJECTED_UNCERTAIN", "Food Not Detected!",
                    "This image could not be verified as a genuine food photo. Please upload a clear image of the actual food item.",
                    source, shownLabels);
        }

        String status = risk.isMedium() ? "FLAGGED" : "VERIFIED";
        String level = risk.level();

        DonationImageCheck row = persist(data, originalName, email, facts, source, risk.score(), level,
                String.join(" | ", allFlags), status, visionSummary);

        return new VerificationResult(true, "VERIFIED", "Food Image Verified Successfully!",
                "This image contains a valid food item. You can now proceed with submitting your food donation.",
                row.getId(), false, source, shownLabels, level, facts.sha256());
    }

    private VerificationResult rejected(String decision, String title, String message,
                                        String source, List<String> labels) {
        return new VerificationResult(false, decision, title, message, null, false, source, labels, "HIGH", null);
    }

    private DonationImageCheck persist(byte[] data, String originalName, String email, ImageFacts facts,
                                       String source, int score, String level, String flags,
                                       String status, String visionSummary) {

        String stored = UUID.randomUUID() + ("PNG".equals(facts.format()) ? ".png" : ".jpg");
        try {
            Files.createDirectories(root);
            Files.write(root.resolve(stored), data);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not store the donation photo", e);
        }

        DonationImageCheck check = new DonationImageCheck();
        check.setDonorEmail(email);
        check.setOriginalFileName(cleanName(originalName));
        check.setStoredFileName(stored);
        check.setSha256(facts.sha256());
        check.setDHash(facts.isFlat() ? null : ImageForensics.hashToHex(facts.dHash()));
        check.setWidth(facts.width());
        check.setHeight(facts.height());
        check.setSizeBytes(facts.sizeBytes());
        check.setHasExif(facts.hasExif());
        check.setRiskScore(score);
        check.setRiskLevel(level);
        check.setFlags(flags == null ? null : (flags.length() > 950 ? flags.substring(0, 950) : flags));
        check.setStatus(status);
        check.setCaptureSource(source);
        check.setVisionSummary(visionSummary != null && visionSummary.length() > 590
                ? visionSummary.substring(0, 590) : visionSummary);
        return repository.save(check);
    }

    // ------------------------------------------------------------------ claim

    /** The donor submits the donation using a verification id; this checks it really is theirs and usable. */
    public DonationImageCheck claimForDonation(Long verificationId, String donorEmail) {
        return claimForDonation(verificationId, donorEmail, null);
    }

    /** Same as above, additionally verifying SHA-256 binding when supplied by the caller. */
    public DonationImageCheck claimForDonation(Long verificationId, String donorEmail, String expectedSha256) {

        if (verificationId == null) {
            throw new IllegalArgumentException("Please capture and verify a food photo first.");
        }

        DonationImageCheck c = repository.findById(verificationId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Photo verification not found. Please verify the photo again."));

        if (c.getDonorEmail() == null || !c.getDonorEmail().equalsIgnoreCase(donorEmail.trim())) {
            throw new IllegalArgumentException("This photo verification belongs to another account.");
        }
        if (expectedSha256 != null && !expectedSha256.isBlank()
                && !expectedSha256.trim().equalsIgnoreCase(c.getSha256())) {
            throw new IllegalArgumentException("The verification ID does not match the selected food photo. Please verify the new photo again.");
        }
        if (c.getDonationId() != null) {
            throw new IllegalArgumentException(
                    "This verified photo was already used for a donation. Please capture a new photo.");
        }
        if (!USABLE_STATES.contains(c.getStatus())) {
            throw new IllegalArgumentException("This photo did not pass verification.");
        }
        if (c.getCreatedAt() != null
                && c.getCreatedAt().isBefore(LocalDateTime.now().minusMinutes(VERIFICATION_VALID_MINUTES))) {
            throw new IllegalArgumentException("Photo verification expired. Please verify the photo again.");
        }
        return c;
    }

    public void linkDonation(Long checkId, Long donationId) {
        repository.findById(checkId).ifPresent(c -> {
            c.setDonationId(donationId);
            repository.save(c);
        });
    }

    public Optional<DonationImageCheck> findById(Long id) {
        return repository.findById(id);
    }

    // ------------------------------------------------------------------ admin

    public List<DonationImageCheck> reviewQueue() {
        return repository.findByStatusInOrderByRiskScoreDescCreatedAtDesc(List.of("UNDER_REVIEW", "FLAGGED"))
                .stream().filter(c -> c.getDonationId() != null).toList();
    }

    public DonationImageCheck approve(Long id, String adminEmail) {
        return review(id, "APPROVED", adminEmail);
    }

    public DonationImageCheck reject(Long id, String adminEmail) {
        return review(id, "REJECTED", adminEmail);
    }

    private DonationImageCheck review(Long id, String status, String adminEmail) {
        DonationImageCheck c = repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Photo check not found."));
        c.setStatus(status);
        c.setReviewedAt(LocalDateTime.now());
        c.setReviewedBy(adminEmail);
        return repository.save(c);
    }

    public long rejectedCountFor(String donorEmail) {
        return repository.countByDonorEmailIgnoreCaseAndStatus(donorEmail == null ? "" : donorEmail.trim(), "REJECTED");
    }

    public long countByStatus(String status) {
        return repository.countByStatus(status);
    }

    // ------------------------------------------------------------------ files / views

    public Optional<Path> resolveStoredFile(String fileName) {
        if (fileName == null || !SAFE_NAME.matcher(fileName).matches()) {
            return Optional.empty();
        }
        Path path = root.resolve(fileName).normalize();
        if (!path.startsWith(root) || !Files.isRegularFile(path)) {
            return Optional.empty();
        }
        return Optional.of(path);
    }

    public static String publicUrl(String storedFileName) {
        return "/api/donations/images/" + storedFileName;
    }

    public Map<String, Object> toView(DonationImageCheck c, String foodName, String donationStatus) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("donationId", c.getDonationId());
        m.put("foodName", foodName);
        m.put("donationStatus", donationStatus);
        m.put("donorEmail", c.getDonorEmail());
        m.put("imageUrl", publicUrl(c.getStoredFileName()));
        m.put("width", c.getWidth());
        m.put("height", c.getHeight());
        m.put("hasCameraData", c.isHasExif());
        m.put("captureSource", c.getCaptureSource());
        m.put("visionSummary", c.getVisionSummary());
        m.put("riskScore", c.getRiskScore());
        m.put("riskLevel", c.getRiskLevel());
        m.put("flags", UserRiskService.splitFlags(c.getFlags()));
        m.put("status", c.getStatus());
        m.put("uploadedAt", c.getCreatedAt() == null ? null : c.getCreatedAt().toString());
        return m;
    }

    private static String cleanName(String name) {
        if (name == null) {
            return null;
        }
        String n = name.replaceAll("[\\r\\n\\\\/]", "_");
        return n.length() > 200 ? n.substring(0, 200) : n;
    }
}
