package com.foodwaste.foodwaste.service;

import com.foodwaste.foodwaste.dto.DeliveryAssignRequest;
import com.foodwaste.foodwaste.dto.DeliveryLocationUpdateRequest;
import com.foodwaste.foodwaste.dto.DeliveryResponse;
import com.foodwaste.foodwaste.model.*;
import com.foodwaste.foodwaste.repository.*;
import com.foodwaste.foodwaste.service.AuthTokenService.AuthenticatedUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class DeliveryService {

    private static final double URBAN_SPEED_KMH = 25.0;
    private static final double MAX_RELIABLE_ACCURACY_METERS = 500.0;

    private final DeliveryRepository deliveryRepository;
    private final DeliveryAgentRepository agentRepository;
    private final DeliveryLocationLogRepository locationLogRepository;
    private final FoodRequestRepository foodRequestRepository;
    private final FoodDonationRepository foodDonationRepository;
    private final DonorRepository donorRepository;
    private final NGORepository ngoRepository;
    private final FoodNotificationService foodNotificationService;

    public DeliveryService(
            DeliveryRepository deliveryRepository,
            DeliveryAgentRepository agentRepository,
            DeliveryLocationLogRepository locationLogRepository,
            FoodRequestRepository foodRequestRepository,
            FoodDonationRepository foodDonationRepository,
            DonorRepository donorRepository,
            NGORepository ngoRepository,
            FoodNotificationService foodNotificationService) {
        this.deliveryRepository = deliveryRepository;
        this.agentRepository = agentRepository;
        this.locationLogRepository = locationLogRepository;
        this.foodRequestRepository = foodRequestRepository;
        this.foodDonationRepository = foodDonationRepository;
        this.donorRepository = donorRepository;
        this.ngoRepository = ngoRepository;
        this.foodNotificationService = foodNotificationService;
    }

    @Transactional
    public DeliveryResponse assignDelivery(DeliveryAssignRequest req, AuthenticatedUser actor) {
        if (req == null || req.getFoodRequestId() == null || req.getDeliveryAgentId() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Food request ID and delivery agent ID are required."
            );
        }

        FoodRequest foodRequest = foodRequestRepository.findById(req.getFoodRequestId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Food request not found."));

        String requestStatus = foodRequest.getStatus() == null ? "" : foodRequest.getStatus().toUpperCase(Locale.ROOT);
        if (!"APPROVED".equals(requestStatus) && !"PARTIALLY_APPROVED".equals(requestStatus)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Delivery can only be assigned after the food request is approved by the donor."
            );
        }

        FoodDonation donation = foodDonationRepository.findById(foodRequest.getDonationId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Food donation not found."));

        // Only the owning donor or admin can assign a delivery
        boolean isAdmin = "ADMIN".equals(actor.role());
        boolean isOwningDonor = "DONOR".equals(actor.role())
                && donation.getDonorEmail() != null
                && donation.getDonorEmail().trim().equalsIgnoreCase(actor.email());

        if (!isAdmin && !isOwningDonor) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the donor of this food or an admin can assign a delivery agent."
            );
        }

        if (deliveryRepository.existsByFoodRequestId(foodRequest.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A delivery agent is already assigned to this food request."
            );
        }

        DeliveryAgent agent = agentRepository.findById(req.getDeliveryAgentId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Delivery agent not found."));

        if (!agent.isActive()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected delivery agent is inactive.");
        }

        Delivery delivery = new Delivery();
        delivery.setFoodRequest(foodRequest);
        delivery.setDonation(donation);
        delivery.setDonorEmail(donation.getDonorEmail());
        if (donation.getDonorEmail() != null) {
            donorRepository.findByEmail(donation.getDonorEmail().trim().toLowerCase(Locale.ROOT))
                    .ifPresent(delivery::setDonor);
        }

        NGO ngo = resolveNgo(foodRequest);
        delivery.setNgo(ngo);
        delivery.setNgoEmail(foodRequest.getContactEmail());

        delivery.setDeliveryAgent(agent);
        delivery.setAgentName(agent.getName());
        delivery.setAgentContactNumber(agent.getContactNumber());
        delivery.setStatus(DeliveryStatus.DELIVERY_AGENT_ASSIGNED);
        delivery.setAssignedAt(LocalDateTime.now());
        delivery.setPickupLocation(donation.getLocation());

        String dropLocation = req.getDropLocation();
        if ((dropLocation == null || dropLocation.isBlank()) && ngo != null && ngo.getAddress() != null) {
            dropLocation = ngo.getAddress();
        }
        delivery.setDropLocation(dropLocation);

        if (isValidLatLng(req.getDestinationLat(), req.getDestinationLng())) {
            delivery.setDestinationLat(req.getDestinationLat());
            delivery.setDestinationLng(req.getDestinationLng());
        }

        delivery.setNotes(req.getNotes());
        delivery.setTrackingEnabled(false);

        Delivery saved = deliveryRepository.save(delivery);
        return DeliveryResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<DeliveryResponse> getMyDeliveries(AuthenticatedUser actor) {
        List<Delivery> list = switch (actor.role()) {
            case "ADMIN" -> deliveryRepository.findAllByOrderByAssignedAtDesc();
            case "DONOR" -> deliveryRepository.findByDonorEmailIgnoreCaseOrderByAssignedAtDesc(actor.email());
            case "NGO" -> {
                List<Delivery> byNgoId = deliveryRepository.findByNgoIdOrderByAssignedAtDesc(actor.userId());
                if (!byNgoId.isEmpty()) {
                    yield byNgoId;
                }
                yield deliveryRepository.findByNgoEmailIgnoreCaseOrderByAssignedAtDesc(actor.email());
            }
            case "DELIVERY_AGENT" -> deliveryRepository.findByDeliveryAgentIdOrderByAssignedAtDesc(actor.userId());
            default -> throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Unsupported role.");
        };

        return list.stream().map(DeliveryResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public DeliveryResponse getDeliveryById(Long deliveryId, AuthenticatedUser actor) {
        Delivery delivery = getAuthorizedDelivery(deliveryId, actor);
        return DeliveryResponse.from(delivery);
    }

    @Transactional(readOnly = true)
    public DeliveryResponse getDeliveryByRequestId(Long requestId, AuthenticatedUser actor) {
        Delivery delivery = deliveryRepository.findByFoodRequestId(requestId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "No delivery assigned yet for this food request."
                ));
        ensureReadAccess(delivery, actor);
        return DeliveryResponse.from(delivery);
    }

    @Transactional
    public DeliveryResponse updateStatus(Long deliveryId, String nextStatusRaw, String notes, AuthenticatedUser actor) {
        Delivery delivery = deliveryRepository.findByIdForUpdate(deliveryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Delivery not found."));
        ensureReadAccess(delivery, actor);

        boolean isAdmin = "ADMIN".equals(actor.role());
        boolean isAssignedAgent = "DELIVERY_AGENT".equals(actor.role())
                && delivery.getDeliveryAgent() != null
                && delivery.getDeliveryAgent().getId().equals(actor.userId());

        if (!isAdmin && !isAssignedAgent) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the assigned delivery agent or admin can update delivery status."
            );
        }

        if (nextStatusRaw == null || nextStatusRaw.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Delivery status is required.");
        }

        DeliveryStatus nextStatus;
        try {
            nextStatus = DeliveryStatus.valueOf(nextStatusRaw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid delivery status: " + nextStatusRaw);
        }

        DeliveryStatus current = delivery.getStatus();
        if (current != null && current.isDelivered()) {
            if (nextStatus.isDelivered()) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "This delivery has already been marked as delivered."
                );
            }
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Cannot change status after delivery has been marked as delivered."
            );
        }
        if (current == nextStatus) {
            return DeliveryResponse.from(delivery);
        }
        if (current != null && !current.canTransitionTo(nextStatus)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Cannot move delivery backward from " + current.getLabel() + " to " + nextStatus.getLabel()
            );
        }

        LocalDateTime now = LocalDateTime.now();
        delivery.setStatus(nextStatus);
        if (notes != null && !notes.isBlank()) {
            delivery.setNotes(notes.trim());
        }

        switch (nextStatus) {
            case FOOD_PICKED_UP -> delivery.setPickedUpAt(now);
            case ON_THE_WAY -> {
                if (delivery.getPickedUpAt() == null) {
                    delivery.setPickedUpAt(now);
                }
                delivery.setOnTheWayAt(now);
            }
            case REACHED_NGO_LOCATION -> {
                if (delivery.getPickedUpAt() == null) {
                    delivery.setPickedUpAt(now);
                }
                if (delivery.getOnTheWayAt() == null) {
                    delivery.setOnTheWayAt(now);
                }
                delivery.setReachedNgoAt(now);
                delivery.setEstimatedArrivalMinutes(0);
            }
            case DELIVERED, DELIVERY_COMPLETED -> {
                if (delivery.getPickedUpAt() == null) {
                    delivery.setPickedUpAt(now);
                }
                if (delivery.getOnTheWayAt() == null) {
                    delivery.setOnTheWayAt(now);
                }
                if (delivery.getReachedNgoAt() == null) {
                    delivery.setReachedNgoAt(now);
                }
                delivery.setCompletedAt(now);
                // Stop location tracking immediately once delivery is completed
                delivery.setTrackingEnabled(false);
                delivery.setEstimatedArrivalMinutes(0);
            }
            default -> {
            }
        }

        Delivery saved = deliveryRepository.save(delivery);
        if (nextStatus.isDelivered()) {
            Long donationId = saved.getDonation() != null ? saved.getDonation().getId() : null;
            updateOverallDonationDeliveryStatus(donationId);
            foodNotificationService.notifyDeliveryCompleted(saved, saved.getDonation(), saved.getFoodRequest());
        }
        return DeliveryResponse.from(saved);
    }

    private void updateOverallDonationDeliveryStatus(Long donationId) {
        if (donationId == null) {
            return;
        }
        FoodDonation donation = foodDonationRepository.findByIdForUpdate(donationId).orElse(null);
        if (donation == null) {
            return;
        }

        List<FoodRequest> requests = foodRequestRepository.findByDonationId(donationId);
        List<Delivery> deliveries = deliveryRepository.findByDonationId(donationId);

        Map<Long, Delivery> deliveryByReq = new HashMap<>();
        for (Delivery d : deliveries) {
            if (d.getFoodRequest() != null) {
                deliveryByReq.put(d.getFoodRequest().getId(), d);
            }
        }

        List<FoodRequest> allocatedRequests = requests.stream()
                .filter(r -> "APPROVED".equalsIgnoreCase(r.getStatus())
                        || "PARTIALLY_APPROVED".equalsIgnoreCase(r.getStatus()))
                .toList();

        boolean anyDelivered = deliveries.stream()
                .anyMatch(d -> d.getStatus() != null && d.getStatus().isDelivered());

        if (!anyDelivered) {
            return;
        }

        boolean allAllocatedDelivered = !allocatedRequests.isEmpty()
                && allocatedRequests.stream().allMatch(r -> {
                    Delivery d = deliveryByReq.get(r.getId());
                    return d != null && d.getStatus() != null && d.getStatus().isDelivered();
                });

        int remaining = donation.getRemainingQuantity() != null ? donation.getRemainingQuantity() : 0;

        if (remaining == 0 && allAllocatedDelivered) {
            donation.setDeliveryStatus("DELIVERED");
            donation.setStatus("DELIVERED");
        } else {
            donation.setDeliveryStatus("PARTIALLY_DELIVERED");
            if (remaining == 0) {
                donation.setStatus("PARTIALLY_DELIVERED");
            }
        }
        foodDonationRepository.save(donation);
    }

    @Transactional
    public DeliveryResponse updateTrackingConsent(Long deliveryId, boolean enabled, AuthenticatedUser actor) {
        Delivery delivery = getAuthorizedDelivery(deliveryId, actor);

        boolean isAssignedAgent = "DELIVERY_AGENT".equals(actor.role())
                && delivery.getDeliveryAgent() != null
                && delivery.getDeliveryAgent().getId().equals(actor.userId());

        if (!isAssignedAgent) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the authorized delivery agent can grant or revoke location tracking permission."
            );
        }

        if (enabled && delivery.getStatus() != null && delivery.getStatus().isDelivered()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Location tracking can only be enabled while an active delivery is in progress."
            );
        }

        delivery.setTrackingEnabled(enabled);
        if (!enabled) {
            delivery.setCurrentLat(null);
            delivery.setCurrentLng(null);
            delivery.setLocationAccuracyMeters(null);
            delivery.setEstimatedArrivalMinutes(null);
        }

        return DeliveryResponse.from(deliveryRepository.save(delivery));
    }

    @Transactional
    public DeliveryResponse updateLocation(
            Long deliveryId,
            DeliveryLocationUpdateRequest req,
            AuthenticatedUser actor) {
        Delivery delivery = getAuthorizedDelivery(deliveryId, actor);

        boolean isAssignedAgent = "DELIVERY_AGENT".equals(actor.role())
                && delivery.getDeliveryAgent() != null
                && delivery.getDeliveryAgent().getId().equals(actor.userId());

        if (!isAssignedAgent) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the authorized delivery agent can update delivery location."
            );
        }

        if (delivery.getStatus() != null && delivery.getStatus().isDelivered()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Cannot collect location after delivery is completed."
            );
        }

        if (!delivery.isTrackingEnabled()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Location tracking is not enabled. Delivery agent permission is required."
            );
        }

        if (req == null || !isValidLatLng(req.getLatitude(), req.getLongitude())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Valid latitude and longitude are required.");
        }

        LocalDateTime now = LocalDateTime.now();
        delivery.setCurrentLat(req.getLatitude());
        delivery.setCurrentLng(req.getLongitude());
        delivery.setLocationAccuracyMeters(req.getAccuracyMeters());
        delivery.setLastLocationUpdatedAt(now);

        updateEstimatedArrival(delivery);

        DeliveryLocationLog log = new DeliveryLocationLog();
        log.setDelivery(delivery);
        log.setLatitude(req.getLatitude());
        log.setLongitude(req.getLongitude());
        log.setAccuracyMeters(req.getAccuracyMeters());
        log.setRecordedAt(now);
        locationLogRepository.save(log);

        return DeliveryResponse.from(deliveryRepository.save(delivery));
    }

    @Transactional
    public DeliveryResponse updateDestination(
            Long deliveryId,
            Double destLat,
            Double destLng,
            String dropLocation,
            AuthenticatedUser actor) {
        Delivery delivery = getAuthorizedDelivery(deliveryId, actor);

        boolean allowed = "ADMIN".equals(actor.role())
                || ("DONOR".equals(actor.role()) && delivery.getDonorEmail() != null
                    && delivery.getDonorEmail().equalsIgnoreCase(actor.email()))
                || ("NGO".equals(actor.role()) && isAssignedNgo(delivery, actor));

        if (!allowed) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are not authorized to update the destination for this delivery."
            );
        }

        if (!isValidLatLng(destLat, destLng)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Valid destination coordinates are required.");
        }

        delivery.setDestinationLat(destLat);
        delivery.setDestinationLng(destLng);
        if (dropLocation != null && !dropLocation.isBlank()) {
            delivery.setDropLocation(dropLocation.trim());
        }
        updateEstimatedArrival(delivery);

        return DeliveryResponse.from(deliveryRepository.save(delivery));
    }

    @Transactional(readOnly = true)
    public List<DeliveryLocationLog> getLocationHistory(Long deliveryId, AuthenticatedUser actor) {
        Delivery delivery = getAuthorizedDelivery(deliveryId, actor);
        if (!delivery.isTrackingEnabled()) {
            return List.of();
        }
        return locationLogRepository.findTop20ByDeliveryIdOrderByRecordedAtDesc(deliveryId);
    }

    private Delivery getAuthorizedDelivery(Long deliveryId, AuthenticatedUser actor) {
        Delivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Delivery not found."));
        ensureReadAccess(delivery, actor);
        return delivery;
    }

    private void ensureReadAccess(Delivery delivery, AuthenticatedUser actor) {
        if ("ADMIN".equals(actor.role())) {
            return;
        }
        if ("DONOR".equals(actor.role())
                && delivery.getDonorEmail() != null
                && delivery.getDonorEmail().trim().equalsIgnoreCase(actor.email())) {
            return;
        }
        if ("NGO".equals(actor.role()) && isAssignedNgo(delivery, actor)) {
            return;
        }
        if ("DELIVERY_AGENT".equals(actor.role())
                && delivery.getDeliveryAgent() != null
                && delivery.getDeliveryAgent().getId().equals(actor.userId())) {
            return;
        }
        throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "You do not have permission to view this delivery."
        );
    }

    private boolean isAssignedNgo(Delivery delivery, AuthenticatedUser actor) {
        if (delivery.getNgo() != null && delivery.getNgo().getId().equals(actor.userId())) {
            return true;
        }
        return delivery.getNgoEmail() != null
                && delivery.getNgoEmail().trim().equalsIgnoreCase(actor.email());
    }

    private NGO resolveNgo(FoodRequest request) {
        if (request.getNgoId() != null) {
            return ngoRepository.findById(request.getNgoId()).orElse(null);
        }
        if (request.getContactEmail() != null && !request.getContactEmail().isBlank()) {
            return ngoRepository.findByEmail(request.getContactEmail().trim().toLowerCase(Locale.ROOT))
                    .orElse(null);
        }
        return null;
    }

    private boolean isValidLatLng(Double lat, Double lng) {
        return lat != null && lng != null
                && !lat.isNaN() && !lng.isNaN()
                && lat >= -90.0 && lat <= 90.0
                && lng >= -180.0 && lng <= 180.0;
    }

    private void updateEstimatedArrival(Delivery delivery) {
        if ((delivery.getStatus() != null && delivery.getStatus().isDelivered())
                || delivery.getStatus() == DeliveryStatus.REACHED_NGO_LOCATION) {
            delivery.setEstimatedArrivalMinutes(0);
            return;
        }
        if (!delivery.isTrackingEnabled()
                || !isValidLatLng(delivery.getCurrentLat(), delivery.getCurrentLng())
                || !isValidLatLng(delivery.getDestinationLat(), delivery.getDestinationLng())) {
            delivery.setEstimatedArrivalMinutes(null);
            return;
        }
        Double acc = delivery.getLocationAccuracyMeters();
        if (acc != null && acc > MAX_RELIABLE_ACCURACY_METERS) {
            delivery.setEstimatedArrivalMinutes(null);
            return;
        }
        double distanceKm = haversineKm(
                delivery.getCurrentLat(), delivery.getCurrentLng(),
                delivery.getDestinationLat(), delivery.getDestinationLng()
        );
        int etaMinutes = Math.max(1, (int) Math.round((distanceKm / URBAN_SPEED_KMH) * 60.0));
        delivery.setEstimatedArrivalMinutes(etaMinutes);
    }

    private double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double earthRadiusKm = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return earthRadiusKm * c;
    }
}
