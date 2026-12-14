
package com.foodwaste.foodwaste.service;

import com.foodwaste.foodwaste.model.PushSubscription;
import com.foodwaste.foodwaste.repository.PushSubscriptionRepository;
import java.security.Security;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;

import org.apache.http.HttpResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PushNotificationService {

    private final PushSubscriptionRepository repository;
    private final PushService pushService;

    public PushNotificationService(
            PushSubscriptionRepository repository,
            @Value("${vapid.public-key}") String publicKey,
            @Value("${vapid.private-key}") String privateKey
    ) throws Exception {

        this.repository = repository;
Security.addProvider(new BouncyCastleProvider());

        this.pushService = new PushService(
                publicKey,
                privateKey,
                "mailto:admin@foodsync.com"
        );
    }

    public void saveSubscription(
            String endpoint,
            String p256dh,
            String auth
    ) {
        PushSubscription subscription = repository
                .findByEndpoint(endpoint)
                .orElse(new PushSubscription());

        subscription.setEndpoint(endpoint);
        subscription.setP256dh(p256dh);
        subscription.setAuth(auth);

        repository.save(subscription);
    }

    public void sendNotification(String title, String message) {

        List<PushSubscription> subscriptions =
                repository.findAll();

        for (PushSubscription subscription : subscriptions) {

            try {
                Notification notification = new Notification(
                        subscription.getEndpoint(),
                        subscription.getP256dh(),
                        subscription.getAuth(),
                        "{\"title\":\"" + escape(title)
                                + "\",\"body\":\"" + escape(message) + "\"}"
                );

                HttpResponse response = pushService.send(notification);

                System.out.println(
                        "Push notification response: "
                                + response.getStatusLine()
                );

            } catch (Exception e) {
                System.err.println(
                        "Failed to send push notification: "
                                + e.getMessage()
                );
            }
        }
    }

    private String escape(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }
    
}
