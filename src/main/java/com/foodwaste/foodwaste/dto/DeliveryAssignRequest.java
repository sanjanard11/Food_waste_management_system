package com.foodwaste.foodwaste.dto;

public class DeliveryAssignRequest {

    private Long foodRequestId;
    private Long deliveryAgentId;
    private String dropLocation;
    private Double destinationLat;
    private Double destinationLng;
    private String notes;

    public DeliveryAssignRequest() {
    }

    public Long getFoodRequestId() {
        return foodRequestId;
    }

    public void setFoodRequestId(Long foodRequestId) {
        this.foodRequestId = foodRequestId;
    }

    public Long getDeliveryAgentId() {
        return deliveryAgentId;
    }

    public void setDeliveryAgentId(Long deliveryAgentId) {
        this.deliveryAgentId = deliveryAgentId;
    }

    public String getDropLocation() {
        return dropLocation;
    }

    public void setDropLocation(String dropLocation) {
        this.dropLocation = dropLocation;
    }

    public Double getDestinationLat() {
        return destinationLat;
    }

    public void setDestinationLat(Double destinationLat) {
        this.destinationLat = destinationLat;
    }

    public Double getDestinationLng() {
        return destinationLng;
    }

    public void setDestinationLng(Double destinationLng) {
        this.destinationLng = destinationLng;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
