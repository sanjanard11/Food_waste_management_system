package com.foodwaste.foodwaste.controller;

import com.foodwaste.foodwaste.service.EmailService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/email")
@CrossOrigin(origins = "*")
public class EmailTestController {

    private final EmailService emailService;

    public EmailTestController(EmailService emailService) {
        this.emailService = emailService;
    }

    @GetMapping("/test")
    public String testEmail(@RequestParam String to) {

        emailService.sendEmail(
            to,
            "FoodSync Email Test",
            "Hello! This is a test email from FoodSync. Email notifications are working successfully."
        );

        return "Test email sent successfully!";
    }
}