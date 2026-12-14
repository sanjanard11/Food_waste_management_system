package com.foodwaste.foodwaste.service;

import com.foodwaste.foodwaste.model.DeliveryAgent;
import com.foodwaste.foodwaste.repository.DeliveryAgentRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class DeliveryAgentService {

    private final DeliveryAgentRepository repository;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public DeliveryAgentService(DeliveryAgentRepository repository) {
        this.repository = repository;
    }

    public DeliveryAgent register(DeliveryAgent agent) {
        if (agent == null || isBlank(agent.getName()) || isBlank(agent.getEmail())
                || isBlank(agent.getPassword()) || isBlank(agent.getContactNumber())) {
            throw new IllegalArgumentException(
                    "Name, email, contact number, and password are required."
            );
        }

        String normalizedEmail = agent.getEmail().trim().toLowerCase(Locale.ROOT);
        if (repository.existsByEmail(normalizedEmail)) {
            throw new IllegalArgumentException("This delivery agent email is already registered.");
        }

        agent.setName(agent.getName().trim());
        agent.setEmail(normalizedEmail);
        agent.setContactNumber(agent.getContactNumber().trim());
        if (agent.getVehicleInfo() != null) {
            agent.setVehicleInfo(agent.getVehicleInfo().trim());
        }
        agent.setPassword(passwordEncoder.encode(agent.getPassword()));
        agent.setActive(true);

        return repository.save(agent);
    }

    public DeliveryAgent login(String email, String password) {
        if (isBlank(email) || isBlank(password)) {
            throw new IllegalArgumentException("Please enter email and password.");
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        DeliveryAgent agent = repository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new IllegalArgumentException("Invalid email or password."));

        if (!passwordEncoder.matches(password, agent.getPassword())) {
            throw new IllegalArgumentException("Invalid email or password.");
        }

        if (!agent.isActive()) {
            throw new IllegalStateException("This delivery agent account is currently inactive.");
        }

        return agent;
    }

    public List<DeliveryAgent> getActiveAgents() {
        return repository.findByActiveTrueOrderByNameAsc();
    }

    public List<DeliveryAgent> getAllAgents() {
        return repository.findAll();
    }

    public DeliveryAgent getById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Delivery agent not found."));
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
