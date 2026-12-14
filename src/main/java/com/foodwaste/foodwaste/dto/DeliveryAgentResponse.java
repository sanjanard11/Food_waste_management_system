package com.foodwaste.foodwaste.dto;

import com.foodwaste.foodwaste.model.DeliveryAgent;
import java.time.LocalDateTime;

public class DeliveryAgentResponse {

    private Long id;
    private String name;
    private String email;
    private String contactNumber;
    private String vehicleInfo;
    private boolean active;
    private LocalDateTime createdAt;

    public DeliveryAgentResponse() {
    }

    public static DeliveryAgentResponse from(DeliveryAgent agent) {
        DeliveryAgentResponse dto = new DeliveryAgentResponse();
        dto.id = agent.getId();
        dto.name = agent.getName();
        dto.email = agent.getEmail();
        dto.contactNumber = agent.getContactNumber();
        dto.vehicleInfo = agent.getVehicleInfo();
        dto.active = agent.isActive();
        dto.createdAt = agent.getCreatedAt();
        return dto;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getContactNumber() {
        return contactNumber;
    }

    public String getVehicleInfo() {
        return vehicleInfo;
    }

    public boolean isActive() {
        return active;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
