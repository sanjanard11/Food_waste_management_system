
package com.foodwaste.foodwaste.service;

import com.foodwaste.foodwaste.model.FoodDonation;
import com.foodwaste.foodwaste.model.FoodRequest;
import com.foodwaste.foodwaste.repository.FoodDonationRepository;
import com.foodwaste.foodwaste.repository.FoodRequestRepository;
import com.foodwaste.foodwaste.repository.NGORepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class FoodRequestService {

    private final FoodRequestRepository requestRepository;
    private final FoodDonationRepository donationRepository;
    private final EmailService emailService;
    private final FoodNotificationService notificationService;
    private final NGORepository ngoRepository;

    public FoodRequestService(
            FoodRequestRepository requestRepository,
            FoodDonationRepository donationRepository,
            EmailService emailService,
            FoodNotificationService notificationService,
            NGORepository ngoRepository) {

        this.requestRepository = requestRepository;
        this.donationRepository = donationRepository;
        this.emailService = emailService;
        this.notificationService = notificationService;
        this.ngoRepository = ngoRepository;
    }

    // Create a new NGO food request
    @Transactional
    public FoodRequest createRequest(FoodRequest request) {

        if (request.getDonationId() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Donation ID is required");
        }

        if (request.getRequestedQuantity() == null
                || request.getRequestedQuantity() <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Requested quantity must be greater than zero");
        }

        FoodDonation donation = donationRepository
                .findByIdForUpdate(request.getDonationId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Donation not found"));

        if (!"AVAILABLE".equalsIgnoreCase(donation.getStatus())
                && !"PARTIALLY_ALLOCATED".equalsIgnoreCase(
                        donation.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "This donation is not available");
        }

        if (donation.getExpiryTime() == null
                || !donation.getExpiryTime().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "This donation has expired or has no expiry time");
        }

        int remainingQuantity = donation.getRemainingQuantity() == null
                ? (donation.getQuantity() == null
                    ? 0 : donation.getQuantity())
                : donation.getRemainingQuantity();

        if (remainingQuantity <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "No food quantity is currently available");
        }

        if (request.getRequestedQuantity() > remainingQuantity) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Requested quantity exceeds the remaining food quantity: "
                            + remainingQuantity);
        }

        request.setId(null);
        request.setApprovedQuantity(0);
        request.setStatus("PENDING");

        if (request.getNgoId() == null
                && request.getContactEmail() != null
                && !request.getContactEmail().isBlank()) {
            ngoRepository.findByEmail(request.getContactEmail().trim().toLowerCase(Locale.ROOT))
                    .ifPresent(ngo -> request.setNgoId(ngo.getId()));
        }

        FoodRequest savedRequest = requestRepository.save(request);


        return savedRequest;
    }

    // Get all food requests
    public List<FoodRequest> getAllRequests() {
        return requestRepository.findAll();
    }

    public List<FoodRequest> getRequestsForDonor(String donorEmail) {
        if (donorEmail == null || donorEmail.isBlank()) {
            return List.of();
        }
        List<FoodDonation> donations = donationRepository
                .findByDonorEmailIgnoreCaseOrderByIdDesc(donorEmail.trim());
        if (donations.isEmpty()) {
            return List.of();
        }
        List<Long> donationIds = donations.stream().map(FoodDonation::getId).toList();
        return requestRepository.findByDonationIdInOrderByRequestedAtDesc(donationIds);
    }

    public List<FoodRequest> getRequestsForNgo(Long ngoId, String email) {
        if (ngoId != null) {
            List<FoodRequest> byNgoId = requestRepository.findByNgoIdOrderByRequestedAtDesc(ngoId);
            if (!byNgoId.isEmpty()) {
                return byNgoId;
            }
        }
        if (email != null && !email.isBlank()) {
            return requestRepository.findByContactEmailIgnoreCaseOrderByRequestedAtDesc(email.trim());
        }
        return List.of();
    }

    // Get request by ID
    public FoodRequest getRequestById(Long id) {
        return requestRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Food request not found: " + id));
    }

    // Approve NGO food request
    @Transactional
    public FoodRequest approveRequest(
            Long requestId, Integer approvedQuantity) {

        FoodRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Food request not found"));

        if (!"PENDING".equalsIgnoreCase(request.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Only pending requests can be approved");
        }

        if (approvedQuantity == null
                || approvedQuantity <= 0
                || approvedQuantity > request.getRequestedQuantity()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Approved quantity must be positive and cannot exceed the requested quantity");
        }

        // Lock donation to prevent simultaneous over-allocation
        FoodDonation donation = donationRepository
                .findByIdForUpdate(request.getDonationId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Donation not found"));

        // Reload request after obtaining donation lock
        request = requestRepository.findById(requestId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Food request not found"));

        if (!"PENDING".equalsIgnoreCase(request.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "This request has already been processed");
        }

        if (!"AVAILABLE".equalsIgnoreCase(donation.getStatus())
                && !"PARTIALLY_ALLOCATED".equalsIgnoreCase(
                        donation.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "This donation is no longer available");
        }

        if (donation.getExpiryTime() == null
                || !donation.getExpiryTime().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "This donation has expired");
        }

        int remainingQuantity = donation.getRemainingQuantity() == null
                ? (donation.getQuantity() == null
                    ? 0 : donation.getQuantity())
                : donation.getRemainingQuantity();

        if (remainingQuantity <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No food quantity remains available");
        }

        if (approvedQuantity > remainingQuantity) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only " + remainingQuantity
                            + " units remain available for approval");
        }

        // Update request status
        request.setApprovedQuantity(approvedQuantity);

        String notificationTitle;

        if (approvedQuantity.equals(request.getRequestedQuantity())) {
            request.setStatus("APPROVED");
            notificationTitle = "Food Request Approved";
        } else {
            request.setStatus("PARTIALLY_APPROVED");
            notificationTitle = "Food Request Partially Approved";
        }

        // Deduct approved quantity from donation
        int updatedRemainingQuantity =
                remainingQuantity - approvedQuantity;

        donation.setRemainingQuantity(updatedRemainingQuantity);

        // Update donation status
        if (updatedRemainingQuantity == 0) {
            donation.setStatus("ALLOCATED");
        } else if (updatedRemainingQuantity < donation.getQuantity()) {
            donation.setStatus("PARTIALLY_ALLOCATED");
        } else {
            donation.setStatus("AVAILABLE");
        }

        // Save donation and request
        donationRepository.save(donation);

        FoodRequest savedRequest = requestRepository.save(request);

        // Notify NGO about approval
        if (request.getContactEmail() != null
                && !request.getContactEmail().isBlank()) {

            notificationService.createNotification(
                    request.getContactEmail(),
                    notificationTitle,
                    "The donor approved " + approvedQuantity
                            + " portions of " + donation.getFoodName() + ".",
                    "REQUEST_APPROVED"
            );
        }

        return savedRequest;
    }

    // Reject NGO food request
    @Transactional
    public FoodRequest rejectRequest(Long requestId) {

        FoodRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Food request not found"));

        if (!"PENDING".equalsIgnoreCase(request.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Only pending requests can be rejected");
        }

        request.setApprovedQuantity(0);
        request.setStatus("REJECTED");

        FoodRequest savedRequest = requestRepository.save(request);

        // Notify NGO about rejection
        if (request.getContactEmail() != null
                && !request.getContactEmail().isBlank()) {

            notificationService.createNotification(
                    request.getContactEmail(),
                    "Food Request Rejected",
                    "The donor has rejected your food request.",
                    "REQUEST_REJECTED"
            );
        }

        return savedRequest;
    }
}
