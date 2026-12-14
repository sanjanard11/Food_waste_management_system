
package com.foodwaste.foodwaste.controller;

import com.foodwaste.foodwaste.model.Admin;
import com.foodwaste.foodwaste.service.AdminService;
import com.foodwaste.foodwaste.service.AuthTokenService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@CrossOrigin(origins = "*")
public class AdminController {

    private final AdminService adminService;
    private final AuthTokenService authTokenService;

    public AdminController(AdminService adminService, AuthTokenService authTokenService) {
        this.adminService = adminService;
        this.authTokenService = authTokenService;
    }

    @PostMapping("/register")
    public ResponseEntity<?> registerAdmin(
            @RequestBody Map<String, String> data) {

        try {
            Admin admin = new Admin();
            admin.setAdminName(data.get("adminName"));
            admin.setEmail(data.get("email"));
            admin.setPassword(data.get("password"));

            Admin savedAdmin = adminService.registerAdmin(admin);

            return ResponseEntity.status(HttpStatus.CREATED).body(
                Map.of(
                    "message", "Admin account created successfully!",
                    "adminId", savedAdmin.getId(),
                    "adminName", savedAdmin.getAdminName(),
                    "email", savedAdmin.getEmail()
                )
            );

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(
                Map.of("message", e.getMessage())
            );
        }
    }

    @PostMapping("/login")
    public ResponseEntity<?> loginAdmin(
            @RequestBody Map<String, String> data) {

        try {
            Admin admin = adminService.loginAdmin(
                    data.get("email"),
                    data.get("password")
            );

            String token = authTokenService.generateToken(
                    "ADMIN",
                    admin.getId(),
                    admin.getEmail()
            );

            return ResponseEntity.ok(
                Map.of(
                    "message", "Admin login successful!",
                    "adminId", admin.getId(),
                    "adminName", admin.getAdminName(),
                    "email", admin.getEmail(),
                    "authToken", token
                )
            );

        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(
                Map.of("message", e.getMessage())
            );
        }
    }
}
