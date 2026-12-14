package com.foodwaste.foodwaste.controller;

import com.foodwaste.foodwaste.dto.DeliveryAgentResponse;
import com.foodwaste.foodwaste.model.DeliveryAgent;
import com.foodwaste.foodwaste.service.AuthTokenService;
import com.foodwaste.foodwaste.service.DeliveryAgentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/delivery-agents")
@CrossOrigin(origins = "*")
public class DeliveryAgentController {

    private final DeliveryAgentService agentService;
    private final AuthTokenService authTokenService;

    public DeliveryAgentController(
            DeliveryAgentService agentService,
            AuthTokenService authTokenService) {
        this.agentService = agentService;
        this.authTokenService = authTokenService;
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody DeliveryAgent agent) {
        try {
            DeliveryAgent saved = agentService.register(agent);
            return ResponseEntity.status(HttpStatus.CREATED).body(
                    Map.of(
                            "message", "Delivery agent registered successfully!",
                            "agentId", saved.getId(),
                            "name", saved.getName(),
                            "email", saved.getEmail(),
                            "contactNumber", saved.getContactNumber()
                    )
            );
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> loginData) {
        try {
            DeliveryAgent agent = agentService.login(
                    loginData.get("email"),
                    loginData.get("password")
            );
            String token = authTokenService.generateToken(
                    "DELIVERY_AGENT",
                    agent.getId(),
                    agent.getEmail()
            );
            return ResponseEntity.ok(
                    Map.of(
                            "message", "Delivery agent login successful!",
                            "agentId", agent.getId(),
                            "name", agent.getName(),
                            "email", agent.getEmail(),
                            "contactNumber", agent.getContactNumber(),
                            "authToken", token
                    )
            );
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/available")
    public ResponseEntity<List<DeliveryAgentResponse>> getAvailableAgents(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        authTokenService.requireAuth(authHeader);
        List<DeliveryAgentResponse> agents = agentService.getActiveAgents()
                .stream()
                .map(DeliveryAgentResponse::from)
                .toList();
        return ResponseEntity.ok(agents);
    }

    @GetMapping
    public ResponseEntity<?> getAllAgents(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        AuthTokenService.AuthenticatedUser user = authTokenService.requireAuth(authHeader);
        if (!"ADMIN".equals(user.role())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Only admins can list all delivery agents."));
        }
        List<DeliveryAgentResponse> agents = agentService.getAllAgents()
                .stream()
                .map(DeliveryAgentResponse::from)
                .toList();
        return ResponseEntity.ok(agents);
    }
}
