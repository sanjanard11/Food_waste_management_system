package com.foodwaste.foodwaste.security;

import com.foodwaste.foodwaste.security.ImageForensics.ImageFacts;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the facts about a photo (plus duplicate-lookup results from the
 * database) into a risk score.
 *   score >= 60 -> HIGH   (donation is HELD, admin must approve the photo)
 *   score >= 30 -> MEDIUM (donation is published, admin sees a warning)
 *
 * Honest limit: this is evidence-based screening, not magic. It cannot
 * prove a photo shows real food; it catches re-used / stolen / generated /
 * screenshot / blank photos and sends doubtful ones to a human.
 */
public final class ImageRiskScorer {

    public static final int MEDIUM_AT = 30;
    public static final int HIGH_AT = 60;
    /** Hamming distance (out of 64 bits) at or below which two photos count as the same picture. */
    public static final int NEAR_DUPLICATE_MAX_DISTANCE = 8;
    /**
     * Hamming distance at or below which a GALLERY file is REJECTED as a re-saved copy of another donor's photo.
     * Live camera captures are never rejected for near-duplicates (a new camera frame of the same dish is not a copy).
     */
    public static final int NEAR_DUPLICATE_REJECT_DISTANCE = 2;

    private ImageRiskScorer() {
    }

    public record Duplicates(
            Long exactOtherDonorDonationId,
            boolean exactSameDonor,
            Long nearOtherDonorDonationId,
            boolean nearSameDonor,
            int priorRejectedPhotos) {

        public static Duplicates none() {
            return new Duplicates(null, false, null, false, 0);
        }
    }

    public static RiskVerdict score(ImageFacts f, Duplicates d) {
        return score(f, d, false);
    }

    /**
     * @param cameraCapture true when the browser says the photo was taken live with the camera
     *                      (reported by the client - it cannot be proven by the server). A camera
     *                      frame has no EXIF data, so the "no camera data" rules are skipped for it.
     */
    public static RiskVerdict score(ImageFacts f, Duplicates d, boolean cameraCapture) {
        List<String> flags = new ArrayList<>();
        int score = 0;

        if (d.exactOtherDonorDonationId() != null) {
            score += 70;
            flags.add("Identical photo was already uploaded by a DIFFERENT donor (donation #"
                    + d.exactOtherDonorDonationId() + ")");
        } else if (d.nearOtherDonorDonationId() != null) {
            score += 55;
            flags.add("Photo is visually the same as one from a DIFFERENT donor (donation #"
                    + d.nearOtherDonorDonationId() + ") - possible stolen/edited copy");
        }
        if (d.exactSameDonor()) {
            score += 25;
            flags.add("Same donor already used this exact photo for another donation");
        } else if (d.nearSameDonor()) {
            score += 15;
            flags.add("Donor re-used a very similar photo from an earlier donation");
        }

        if (f.aiMarker() != null) {
            score += 60;
            flags.add("File metadata contains an AI-generation / content-credential marker (" + f.aiMarker() + ")");
        }
        if (f.editorSoftware() != null) {
            score += 25;
            flags.add("Photo was saved by image-editing software (" + f.editorSoftware() + ")");
        }

        if (!cameraCapture) {
            score += 10;
            flags.add("Gallery upload (not captured live with the camera)");
            if ("JPEG".equals(f.format()) && !f.hasExif()) {
                score += 12;
                flags.add("No camera (EXIF) data - typical of downloaded or forwarded images");
            } else if ("PNG".equals(f.format()) && !f.hasExif()) {
                score += 10;
                flags.add("PNG file - camera photos are normally JPEG");
            }
        }
        if (!cameraCapture && f.screenshotSize() && !f.hasExif()) {
            score += 15;
            flags.add("Image size matches a phone/computer screen - may be a screenshot");
        }
        if (f.isFlat()) {
            score += 20;
            flags.add("Image is almost blank / one flat colour");
        } else if (f.sharpness() < 25) {
            score += 10;
            flags.add("Image is extremely blurry or smooth");
        }
        if (Math.min(f.width(), f.height()) < 400) {
            score += 10;
            flags.add("Very small image (" + f.width() + "x" + f.height() + ")");
        }

        if (d.priorRejectedPhotos() > 0) {
            int extra = Math.min(40, d.priorRejectedPhotos() * 20);
            score += extra;
            flags.add("Donor has " + d.priorRejectedPhotos() + " earlier photo(s) rejected by admin");
        }

        return RiskVerdict.of(score, flags, MEDIUM_AT, HIGH_AT, false);
    }
}
