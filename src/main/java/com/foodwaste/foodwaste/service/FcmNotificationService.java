
package com.foodwaste.foodwaste.service;

import com.foodwaste.foodwaste.model.NGO;
import com.foodwaste.foodwaste.model.NgoFcmToken;
import com.foodwaste.foodwaste.repository.NGORepository;
import com.foodwaste.foodwaste.repository.NgoFcmTokenRepository;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.Notification;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FcmNotificationService {

    private final NGORepository ngoRepository;
    private final NgoFcmTokenRepository tokenRepository;
    private final FirebaseMessaging firebaseMessaging;

    public FcmNotificationService(
            NGORepository ngoRepository,
            NgoFcmTokenRepository tokenRepository,
            FirebaseApp firebaseApp) {

        this.ngoRepository = ngoRepository;
        this.tokenRepository = tokenRepository;

        this.firebaseMessaging =
                FirebaseMessaging.getInstance(firebaseApp);
    }

    @Transactional
    public void registerToken(Long ngoId, String token) {

        NGO ngo = ngoRepository.findById(ngoId)
                .orElseThrow(() ->
                        new IllegalArgumentException("NGO not found"));

        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Invalid FCM token");
        }

        NgoFcmToken savedToken = tokenRepository
                .findByToken(token)
                .orElse(new NgoFcmToken());

        savedToken.setToken(token);
        savedToken.setNgo(ngo);

        tokenRepository.save(savedToken);
    }

    public void sendToAllNGOs(String title, String body) {

        for (NgoFcmToken savedToken : tokenRepository.findAll()) {

            try {
                Message message = Message.builder()
                        .setToken(savedToken.getToken())
                        .setNotification(
                                Notification.builder()
                                        .setTitle(title)
                                        .setBody(body)
                                        .build()
                        )
                        .putData("url", "./available-food.html")
                        .build();

                String response = firebaseMessaging.send(message);

                System.out.println(
                        "FCM notification sent: " + response
                );

            } catch (Exception e) {
                System.err.println(
                        "FCM notification failed: " + e.getMessage()
                );
            }
        }
    }
}
