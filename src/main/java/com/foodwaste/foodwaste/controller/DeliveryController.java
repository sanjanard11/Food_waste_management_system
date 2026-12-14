package com.foodwaste.foodwaste.controller;

import com.foodwaste.foodwaste.dto.DeliveryAssignRequest;
import com.foodwaste.foodwaste.dto.DeliveryLocationUpdateRequest;
import com.foodwaste.foodwaste.dto.DeliveryResponse;
import com.foodwaste.foodwaste.dto.DeliveryStatusUpdateRequest;
import com.foodwaste.foodwaste.model.DeliveryLocationLog;
import com.foodwaste.foodwaste.service.AuthTokenService;
import com.foodwaste.foodwaste.service.AuthTokenService.AuthenticatedUser;
import com.foodwaste.foodwaste.service.DeliveryService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/deliveries")
@CrossOrigin(origins = "*")
public class DeliveryController {

    private final DeliveryService deliveryService;
    private final AuthTokenService authTokenService;

    public DeliveryController(
            DeliveryService deliveryService,
            AuthTokenService authTokenService) {
        this.deliveryService = deliveryService;
        this.authTokenService = authTokenService;
    }

    @PostMapping("/assign")
    public ResponseEntity<DeliveryResponse> assignDelivery(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody DeliveryAssignRequest request) {
        AuthenticatedUser actor = authTokenService.requireAuth(authHeader);
        DeliveryResponse created = deliveryService.assignDelivery(request, actor);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/my")
    public ResponseEntity<List<DeliveryResponse>> getMyDeliveries(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        AuthenticatedUser actor = authTokenService.requireAuth(authHeader);
        return ResponseEntity.ok(deliveryService.getMyDeliveries(actor));
    }

    @GetMapping("/{id}")
    public ResponseEntity<DeliveryResponse> getDeliveryById(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id) {
        AuthenticatedUser actor = authTokenService.requireAuth(authHeader);
        return ResponseEntity.ok(deliveryService.getDeliveryById(id, actor));
    }

    @GetMapping("/request/{requestId}")
    public ResponseEntity<DeliveryResponse> getDeliveryByRequestId(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long requestId) {
        AuthenticatedUser actor = authTokenService.requireAuth(authHeader);
        return ResponseEntity.ok(deliveryService.getDeliveryByRequestId(requestId, actor));
    }

    @PutMapping("/{id}/status")
    public ResponseEntity<DeliveryResponse> updateStatus(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id,
            @RequestBody DeliveryStatusUpdateRequest request) {
        AuthenticatedUser actor = authTokenService.requireAuth(authHeader);
        DeliveryResponse updated = deliveryService.updateStatus(
                id,
                request != null ? request.getStatus() : null,
                request != null ? request.getNotes() : null,
                actor
        );
        return ResponseEntity.ok(updated);
    }

    @PutMapping("/{id}/tracking-consent")
    public ResponseEntity<DeliveryResponse> updateTrackingConsent(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id,
            @RequestBody Map<String, Boolean> body) {
        AuthenticatedUser actor = authTokenService.requireAuth(authHeader);
        boolean enabled = body != null && Boolean.TRUE.equals(body.get("enabled"));
        return ResponseEntity.ok(deliveryService.updateTrackingConsent(id, enabled, actor));
    }

    @PutMapping("/{id}/location")
    public ResponseEntity<DeliveryResponse> updateLocation(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id,
            @RequestBody DeliveryLocationUpdateRequest request) {
        AuthenticatedUser actor = authTokenService.requireAuth(authHeader);
        return ResponseEntity.ok(deliveryService.updateLocation(id, request, actor));
    }

    @PutMapping("/{id}/destination")
    public ResponseEntity<DeliveryResponse> updateDestination(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id,
            @RequestBody Map<String, Object> body) {
        AuthenticatedUser actor = authTokenService.requireAuth(authHeader);
        Double lat = body.get("destinationLat") != null ? Double.valueOf(body.get("destinationLat").toString()) : null;
        Double lng = body.get("destinationLng") != null ? Double.valueOf(body.get("destinationLng").toString()) : null;
        String dropLocation = body.get("dropLocation") != null ? body.get("dropLocation").toString() : null;
        return ResponseEntity.ok(deliveryService.updateDestination(id, lat, lng, dropLocation, actor));
    }

    @GetMapping("/{id}/location-history")
    public ResponseEntity<List<Map<String, Object>>> getLocationHistory(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id) {
        AuthenticatedUser actor = authTokenService.requireAuth(authHeader);
        List<DeliveryLocationLog> logs = deliveryService.getLocationHistory(id, actor);
        List<Map<String, Object>> points = logs.stream()
                .map(log -> Map.<String, Object>of(
                        "latitude", log.getLatitude(),
                        "longitude", log.getLongitude(),
                        "accuracyMeters", log.getAccuracyMeters() != null ? log.getAccuracyMeters() : 0.0,
                        "recordedAt", log.getRecordedAt()
                ))
                .toList();
        return ResponseEntity.ok(points);
    }
}
