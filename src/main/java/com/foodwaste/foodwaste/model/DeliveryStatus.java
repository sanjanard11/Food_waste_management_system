package com.foodwaste.foodwaste.model;

public enum DeliveryStatus {
    DELIVERY_AGENT_ASSIGNED("Delivery Agent Assigned", 1),
    FOOD_PICKED_UP("Food Picked Up", 2),
    ON_THE_WAY("On the Way", 3),
    REACHED_NGO_LOCATION("Reached NGO Location", 4),
    DELIVERY_COMPLETED("Delivery Completed", 5),
    DELIVERED("Delivered", 5);

    private final String label;
    private final int step;

    DeliveryStatus(String label, int step) {
        this.label = label;
        this.step = step;
    }

    public String getLabel() {
        return label;
    }

    public int getStep() {
        return step;
    }

    public boolean isDelivered() {
        return this == DELIVERED || this == DELIVERY_COMPLETED;
    }

    public boolean canTransitionTo(DeliveryStatus next) {
        if (next == null || this.isDelivered()) {
            return false;
        }
        return next.step > this.step;
    }
}
