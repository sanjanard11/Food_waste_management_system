package com.foodwaste.foodwaste.service;

import com.foodwaste.foodwaste.model.NGO;
import com.foodwaste.foodwaste.repository.NGORepository;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class EmailService {

    private final JavaMailSender mailSender;
    private final NGORepository ngoRepository;

    public EmailService(
            JavaMailSender mailSender,
            NGORepository ngoRepository) {
        this.mailSender = mailSender;
        this.ngoRepository = ngoRepository;
    }

    public void sendEmail(String to, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(to);
        message.setSubject(subject);
        message.setText(body);
        mailSender.send(message);
    }

    public void notifyNGOsAboutNewFood(
            String foodName,
            Integer quantity,
            String location,
            String expiryTime) {

        List<NGO> ngos = ngoRepository.findByVerifiedTrue();

        for (NGO ngo : ngos) {
            try {
                System.out.println("Sending notification to: " + ngo.getEmail());
                String body =
                        "Hello " + ngo.getNgoName() + ",\n\n"
                        + "New food is available on FoodSync!\n\n"
                        + "Food: " + foodName + "\n"
                        + "Quantity: " + quantity + "\n"
                        + "Location: " + location + "\n"
                        + "Expiry Time: " + expiryTime + "\n\n"
                        + "Please visit FoodSync to request this food.\n\n"
                        + "FoodSync Team";

                sendEmail(
                        ngo.getEmail(),
                        "New Food Available - FoodSync",
                        body
                );
                System.out.println("Email sent successfully to: " + ngo.getEmail());

            } catch (Exception e) {
    System.err.println(
            "Email failed for NGO: " + ngo.getEmail()
    );
    e.printStackTrace();
}
        }
    }
}