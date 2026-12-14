
package com.foodwaste.foodwaste.controller;

import com.foodwaste.foodwaste.service.FcmNotificationService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/fcm")
@CrossOrigin(origins = "*")
public class FcmNotificationController {

    private final FcmNotificationService fcmService;

    public FcmNotificationController(
            FcmNotificationService fcmService) {
        this.fcmService = fcmService;
    }

    @PostMapping("/register")
    public ResponseEntity<?> registerToken(
            @RequestBody Map<String, Object> data) {

        try {
            Long ngoId = Long.valueOf(
                    data.get("ngoId").toString()
            );

            String token = data.get("token").toString();

            fcmService.registerToken(ngoId, token);

            return ResponseEntity.ok(
                    Map.of(
                            "message",
                            "FoodSync notifications registered successfully!"
                    )
            );

        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    Map.of("message", e.getMessage())
            );
        }
    }
}
