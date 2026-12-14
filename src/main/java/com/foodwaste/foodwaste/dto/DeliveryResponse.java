package com.foodwaste.foodwaste.dto;

import com.foodwaste.foodwaste.model.Delivery;
import com.foodwaste.foodwaste.model.DeliveryStatus;
import java.time.LocalDateTime;

public class DeliveryResponse {

    private Long id;
    private Long foodRequestId;
    private Long donationId;
    private String foodName;
    private Integer approvedQuantity;
    private String donorName;
    private String donorEmail;
    private String donorPhone;
    private Long ngoId;
    private String ngoName;
    private String ngoEmail;
    private String ngoPhone;
    private Long deliveryAgentId;
    private String agentName;
    private String agentContactNumber;
    private String status;
    private String statusLabel;
    private int statusStep;
    private String pickupLocation;
    private Double pickupLat;
    private Double pickupLng;
    private String dropLocation;
    private boolean trackingEnabled;
    private Double currentLat;
    private Double currentLng;
    private Double locationAccuracyMeters;
    private Double destinationLat;
    private Double destinationLng;
    private Integer estimatedArrivalMinutes;
    private String etaMessage;
    private LocalDateTime lastLocationUpdatedAt;
    private LocalDateTime assignedAt;
    private LocalDateTime pickedUpAt;
    private LocalDateTime onTheWayAt;
    private LocalDateTime reachedNgoAt;
    private LocalDateTime completedAt;
    private String notes;

    public DeliveryResponse() {
    }

    public static DeliveryResponse from(Delivery d) {
        DeliveryResponse dto = new DeliveryResponse();
        dto.id = d.getId();
        dto.foodRequestId = d.getFoodRequest() != null ? d.getFoodRequest().getId() : null;
        dto.donationId = d.getDonation() != null ? d.getDonation().getId() : null;
        dto.foodName = d.getDonation() != null ? d.getDonation().getFoodName() : null;
        dto.approvedQuantity = d.getFoodRequest() != null ? d.getFoodRequest().getApprovedQuantity() : null;
        dto.donorName = d.getDonation() != null ? d.getDonation().getDonorName() : null;
        dto.donorEmail = d.getDonorEmail();
        dto.donorPhone = d.getDonor() != null ? d.getDonor().getPhone() : null;
        dto.ngoId = d.getNgo() != null ? d.getNgo().getId() : null;
        dto.ngoName = d.getFoodRequest() != null ? d.getFoodRequest().getNgoName()
                : (d.getNgo() != null ? d.getNgo().getNgoName() : null);
        dto.ngoEmail = d.getNgoEmail();
        dto.ngoPhone = d.getNgo() != null ? d.getNgo().getPhone() : null;
        dto.deliveryAgentId = d.getDeliveryAgent() != null ? d.getDeliveryAgent().getId() : null;
        dto.agentName = d.getAgentName();
        dto.agentContactNumber = d.getAgentContactNumber();

        DeliveryStatus st = d.getStatus() != null ? d.getStatus() : DeliveryStatus.DELIVERY_AGENT_ASSIGNED;
        dto.status = st.name();
        dto.statusLabel = st.getLabel();
        dto.statusStep = st.getStep();

        dto.pickupLocation = d.getPickupLocation();
        dto.pickupLat = d.getDonation() != null ? d.getDonation().getPickupLat() : null;
        dto.pickupLng = d.getDonation() != null ? d.getDonation().getPickupLng() : null;
        dto.dropLocation = d.getDropLocation();
        dto.trackingEnabled = d.isTrackingEnabled();

        // Only expose live coordinates when tracking is enabled or delivery is active with coordinates
        if (d.isTrackingEnabled() && !st.isDelivered()) {
            dto.currentLat = d.getCurrentLat();
            dto.currentLng = d.getCurrentLng();
            dto.locationAccuracyMeters = d.getLocationAccuracyMeters();
        }
        dto.destinationLat = d.getDestinationLat();
        dto.destinationLng = d.getDestinationLng();
        dto.estimatedArrivalMinutes = d.getEstimatedArrivalMinutes();
        dto.etaMessage = buildEtaMessage(d, st);
        dto.lastLocationUpdatedAt = d.getLastLocationUpdatedAt();
        dto.assignedAt = d.getAssignedAt();
        dto.pickedUpAt = d.getPickedUpAt();
        dto.onTheWayAt = d.getOnTheWayAt();
        dto.reachedNgoAt = d.getReachedNgoAt();
        dto.completedAt = d.getCompletedAt();
        dto.notes = d.getNotes();
        return dto;
    }

    private static String buildEtaMessage(Delivery d, DeliveryStatus st) {
        if (st.isDelivered()) {
            return "Delivery completed";
        }
        if (st == DeliveryStatus.REACHED_NGO_LOCATION) {
            return "Arrived at NGO location";
        }
        if (!d.isTrackingEnabled()) {
            return "Location tracking is disabled by the delivery agent";
        }
        if (d.getCurrentLat() == null || d.getCurrentLng() == null) {
            return "Waiting for delivery agent location";
        }
        if (d.getDestinationLat() == null || d.getDestinationLng() == null) {
            return "ETA unavailable (NGO destination coordinates not set)";
        }
        if (d.getEstimatedArrivalMinutes() == null) {
            return "ETA unavailable (location accuracy too low)";
        }
        return d.getEstimatedArrivalMinutes() <= 1
                ? "Arriving in ~1 min"
                : "Estimated arrival in ~" + d.getEstimatedArrivalMinutes() + " mins";
    }

    public Long getId() {
        return id;
    }

    public Long getFoodRequestId() {
        return foodRequestId;
    }

    public Long getDonationId() {
        return donationId;
    }

    public String getFoodName() {
        return foodName;
    }

    public Integer getApprovedQuantity() {
        return approvedQuantity;
    }

    public String getDonorName() {
        return donorName;
    }

    public String getDonorEmail() {
        return donorEmail;
    }

    public String getDonorPhone() {
        return donorPhone;
    }

    public Long getNgoId() {
        return ngoId;
    }

    public String getNgoName() {
        return ngoName;
    }

    public String getNgoEmail() {
        return ngoEmail;
    }

    public String getNgoPhone() {
        return ngoPhone;
    }

    public Long getDeliveryAgentId() {
        return deliveryAgentId;
    }

    public String getAgentName() {
        return agentName;
    }

    public String getAgentContactNumber() {
        return agentContactNumber;
    }

    public String getStatus() {
        return status;
    }

    public String getStatusLabel() {
        return statusLabel;
    }

    public int getStatusStep() {
        return statusStep;
    }

    public Double getPickupLat() {
        return pickupLat;
    }

    public Double getPickupLng() {
        return pickupLng;
    }

    public String getPickupLocation() {
        return pickupLocation;
    }

    public String getDropLocation() {
        return dropLocation;
    }

    public boolean isTrackingEnabled() {
        return trackingEnabled;
    }

    public Double getCurrentLat() {
        return currentLat;
    }

    public Double getCurrentLng() {
        return currentLng;
    }

    public Double getLocationAccuracyMeters() {
        return locationAccuracyMeters;
    }

    public Double getDestinationLat() {
        return destinationLat;
    }

    public Double getDestinationLng() {
        return destinationLng;
    }

    public Integer getEstimatedArrivalMinutes() {
        return estimatedArrivalMinutes;
    }

    public String getEtaMessage() {
        return etaMessage;
    }

    public LocalDateTime getLastLocationUpdatedAt() {
        return lastLocationUpdatedAt;
    }

    public LocalDateTime getAssignedAt() {
        return assignedAt;
    }

    public LocalDateTime getPickedUpAt() {
        return pickedUpAt;
    }

    public LocalDateTime getOnTheWayAt() {
        return onTheWayAt;
    }

    public LocalDateTime getReachedNgoAt() {
        return reachedNgoAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public String getNotes() {
        return notes;
    }
}
