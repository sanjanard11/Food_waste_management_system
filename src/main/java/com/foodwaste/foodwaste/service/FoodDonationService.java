
package com.foodwaste.foodwaste.service;

import com.foodwaste.foodwaste.model.FoodDonation;
import com.foodwaste.foodwaste.repository.FoodDonationRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class FoodDonationService {

    private final FoodDonationRepository repository;
    private final EmailService emailService;
    private final FoodNotificationService notificationService;

    public FoodDonationService(
            FoodDonationRepository repository,
            EmailService emailService,
            FoodNotificationService notificationService) {

        this.repository = repository;
        this.emailService = emailService;
        this.notificationService = notificationService;
    }

    // Add donation and notify verified NGOs
    @Transactional
    public FoodDonation addDonation(FoodDonation donation) {
        return addDonation(donation, false);
    }

    /**
     * @param holdForReview true when the photo check says "suspicious": the donation is saved as
     *                      PENDING_REVIEW, hidden from NGOs and nobody is notified until an admin approves it.
     */
    @Transactional
    public FoodDonation addDonation(FoodDonation donation, boolean holdForReview) {

        if (donation.getQuantity() == null
                || donation.getQuantity() <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Donation quantity must be greater than zero");
        }

        if (donation.getExpiryTime() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Expiry time is required");
        }

        // Trim donor email before saving
        if (donation.getDonorEmail() != null) {
            donation.setDonorEmail(
                    donation.getDonorEmail().trim());
        }

        donation.setId(null);
        donation.setRemainingQuantity(donation.getQuantity());

        updateDonationStatus(donation);

        if (holdForReview && !"EXPIRED".equalsIgnoreCase(donation.getStatus())) {
            donation.setStatus("PENDING_REVIEW");
        }

        FoodDonation savedDonation = repository.save(donation);

        if ("AVAILABLE".equalsIgnoreCase(savedDonation.getStatus())) {
            notifyAboutNewDonation(savedDonation);
        }

        return savedDonation;
    }

    private void notifyAboutNewDonation(FoodDonation savedDonation) {

        // Save in-app notifications for every verified NGO
        notificationService.notifyNGOs(savedDonation);

        // Send existing email notifications
        try {
            emailService.notifyNGOsAboutNewFood(
                    savedDonation.getFoodName(),
                    savedDonation.getRemainingQuantity(),
                    savedDonation.getLocation(),
                    savedDonation.getExpiryTime().toString()
            );
        } catch (Exception e) {
            System.err.println(
                "Email notification failed: " + e.getMessage()
            );
        }
    }

    // Admin approved the photo: publish the held donation and notify NGOs
    @Transactional
    public FoodDonation releaseHeldDonation(Long id) {

        FoodDonation donation = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Food donation not found: " + id));

        if (!"PENDING_REVIEW".equalsIgnoreCase(donation.getStatus())) {
            return donation;
        }

        updateDonationStatus(donation);
        FoodDonation saved = repository.save(donation);

        if ("AVAILABLE".equalsIgnoreCase(saved.getStatus())) {
            notifyAboutNewDonation(saved);
        }

        return saved;
    }

    // Admin rejected the photo: the donation is never shown to NGOs
    @Transactional
    public FoodDonation rejectHeldDonation(Long id) {

        FoodDonation donation = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Food donation not found: " + id));

        if (!"ALLOCATED".equalsIgnoreCase(donation.getStatus())) {
            donation.setStatus("REJECTED");
            return repository.save(donation);
        }

        return donation;
    }

    private void updateDonationStatus(FoodDonation donation) {

        if (donation.getExpiryTime() == null
                || !donation.getExpiryTime().isAfter(LocalDateTime.now())) {

            donation.setStatus("EXPIRED");
            return;
        }

        Integer remaining = donation.getRemainingQuantity();
        Integer total = donation.getQuantity();

        if (remaining == null || total == null || remaining < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid donation quantity");
        }

        if (remaining == 0) {
            donation.setStatus("ALLOCATED");
        } else if (remaining < total) {
            donation.setStatus("PARTIALLY_ALLOCATED");
        } else {
            donation.setStatus("AVAILABLE");
        }
    }

    private boolean checkExpiry(FoodDonation donation) {

        String status = donation.getStatus();

        if (("AVAILABLE".equalsIgnoreCase(status)
                || "PARTIALLY_ALLOCATED".equalsIgnoreCase(status))
                && (donation.getExpiryTime() == null
                || !donation.getExpiryTime().isAfter(LocalDateTime.now()))) {

            donation.setStatus("EXPIRED");
            return true;
        }

        return false;
    }

    @Transactional
    public List<FoodDonation> getAllDonations() {

        List<FoodDonation> donations = repository.findAll();

        boolean updated = false;

        for (FoodDonation donation : donations) {
            if (checkExpiry(donation)) {
                updated = true;
            }
        }

        if (updated) {
            repository.saveAll(donations);
        }

        return donations;
    }

    @Transactional
    public FoodDonation getDonationById(Long id) {

        FoodDonation donation = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Food donation not found: " + id));

        if (checkExpiry(donation)) {
            repository.save(donation);
        }

        return donation;
    }

    @Transactional
    public FoodDonation updateDonation(
            Long id, FoodDonation updatedDonation) {

        FoodDonation existing = getDonationById(id);

        if ("CANCELLED".equalsIgnoreCase(existing.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Cancelled donations cannot be updated");
        }

        if ("PENDING_REVIEW".equalsIgnoreCase(existing.getStatus())
                || "REJECTED".equalsIgnoreCase(existing.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Donations under photo review cannot be edited");
        }

        if ("DELIVERED".equalsIgnoreCase(existing.getStatus())
                || "PARTIALLY_DELIVERED".equalsIgnoreCase(existing.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Delivered donations cannot be updated");
        }

        if (updatedDonation.getQuantity() == null
                || updatedDonation.getQuantity() <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Donation quantity must be greater than zero");
        }

        if (updatedDonation.getExpiryTime() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Expiry time is required");
        }

        int oldQuantity = existing.getQuantity();
        int oldRemaining = existing.getRemainingQuantity() == null
                ? oldQuantity : existing.getRemainingQuantity();

        int alreadyAllocated = oldQuantity - oldRemaining;

        if (updatedDonation.getQuantity() < alreadyAllocated) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "New quantity cannot be less than allocated quantity");
        }

        existing.setDonorName(updatedDonation.getDonorName());
        existing.setFoodName(updatedDonation.getFoodName());
        existing.setLocation(updatedDonation.getLocation());
        existing.setPreparedAt(updatedDonation.getPreparedAt());
        existing.setExpiryTime(updatedDonation.getExpiryTime());
        existing.setQuantity(updatedDonation.getQuantity());

        int newRemaining =
                updatedDonation.getQuantity() - alreadyAllocated;

        existing.setRemainingQuantity(newRemaining);

        updateDonationStatus(existing);

        return repository.save(existing);
    }

    @Transactional
    public FoodDonation cancelDonation(Long id) {

        FoodDonation existing = getDonationById(id);

        if ("ALLOCATED".equalsIgnoreCase(existing.getStatus())
                || "EXPIRED".equalsIgnoreCase(existing.getStatus())
                || "DELIVERED".equalsIgnoreCase(existing.getStatus())
                || "PARTIALLY_DELIVERED".equalsIgnoreCase(existing.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Expired, allocated, or delivered donations cannot be cancelled");
        }

        existing.setStatus("CANCELLED");

        return repository.save(existing);
    }

    @Transactional
    public List<FoodDonation> getAvailableDonations() {

        LocalDateTime now = LocalDateTime.now();

        return getAllDonations().stream()
                .filter(donation ->
                        ("AVAILABLE".equalsIgnoreCase(donation.getStatus())
                        || "PARTIALLY_ALLOCATED".equalsIgnoreCase(
                                donation.getStatus()))
                        && donation.getExpiryTime() != null
                        && donation.getExpiryTime().isAfter(now)
                        && donation.getRemainingQuantity() != null
                        && donation.getRemainingQuantity() > 0)
                .toList();
    }
}
