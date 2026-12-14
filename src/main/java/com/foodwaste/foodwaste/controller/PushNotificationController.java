
package com.foodwaste.foodwaste.controller;

import com.foodwaste.foodwaste.service.PushNotificationService;

import org.springframework.web.bind.annotation.*;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;

@RestController
@RequestMapping("/api/push")
@CrossOrigin(origins = "*")
public class PushNotificationController {

    private final PushNotificationService service;

    public PushNotificationController(PushNotificationService service) {
        this.service = service;
    }
    @Value("${vapid.public-key}")
private String publicKey;

    @PostMapping("/subscribe")
    public String subscribe(@RequestBody Map<String, Object> data) {

        Object keysObject = data.get("keys");

if (!(keysObject instanceof Map<?, ?> keys)) {
    throw new IllegalArgumentException("Invalid subscription keys");
}

        String endpoint = (String) data.get("endpoint");
        String p256dh = (String) keys.get("p256dh");
        String auth = (String) keys.get("auth");

        service.saveSubscription(endpoint, p256dh, auth);

        return "Subscription saved successfully";
    }

    @PostMapping("/test")
    public String testNotification() {

        service.sendNotification(
                "FoodSync",
                "Push notifications are working!"
        );

        return "Test notification sent";
    }
    @GetMapping("/public-key")
public String getPublicKey() {
    return publicKey;
}
}
