
package com.foodwaste.foodwaste.service;

import com.foodwaste.foodwaste.model.Admin;
import com.foodwaste.foodwaste.repository.AdminRepository;

import org.springframework.stereotype.Service;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Locale;

@Service
public class AdminService {

    private final AdminRepository adminRepository;

    private final BCryptPasswordEncoder passwordEncoder =
            new BCryptPasswordEncoder();

    public AdminService(AdminRepository adminRepository) {
        this.adminRepository = adminRepository;
    }

    public Admin registerAdmin(Admin admin) {

        if (admin.getAdminName() == null ||
                admin.getEmail() == null ||
                admin.getPassword() == null ||
                admin.getAdminName().trim().isEmpty() ||
                admin.getEmail().trim().isEmpty() ||
                admin.getPassword().isEmpty()) {
            throw new IllegalArgumentException(
                    "Please enter admin name, email and password."
            );
        }

        String email = admin.getEmail().trim().toLowerCase(Locale.ROOT);

        if (adminRepository.existsByEmail(email)) {
            throw new IllegalArgumentException(
                    "This email is already registered."
            );
        }

        admin.setAdminName(admin.getAdminName().trim());
        admin.setEmail(email);
        admin.setPassword(passwordEncoder.encode(admin.getPassword()));

        return adminRepository.save(admin);
    }

    public Admin loginAdmin(String email, String password) {

        if (email == null || password == null ||
                email.trim().isEmpty() || password.isEmpty()) {
            throw new IllegalArgumentException(
                    "Please enter email and password."
            );
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);

        Admin admin = adminRepository.findByEmail(normalizedEmail)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Invalid email or password."
                        )
                );

        if (!passwordEncoder.matches(password, admin.getPassword())) {
            throw new IllegalArgumentException(
                    "Invalid email or password."
            );
        }

        return admin;
    }
}
