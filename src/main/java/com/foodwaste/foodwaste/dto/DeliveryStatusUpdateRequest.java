package com.foodwaste.foodwaste.dto;

public class DeliveryStatusUpdateRequest {

    private String status;
    private String notes;

    public DeliveryStatusUpdateRequest() {
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
