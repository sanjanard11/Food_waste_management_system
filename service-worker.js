
const CACHE_NAME = "foodsync-v1";

// Install service worker
self.addEventListener("install", (event) => {
    self.skipWaiting();
});

// Activate service worker
self.addEventListener("activate", (event) => {
    event.waitUntil(self.clients.claim());
});

// Receive push notification
self.addEventListener("push", (event) => {

    let notificationData = {
        title: "FoodSync",
        body: "You have a new FoodSync notification!"
    };

    if (event.data) {
        try {
            notificationData = {
                ...notificationData,
                ...event.data.json()
            };
        } catch (error) {
            notificationData.body = event.data.text();
        }
    }

    const options = {
        body: notificationData.body,
        icon: "./icon-192.png",
        badge: "./icon-192.png",
        vibrate: [200, 100, 200],
        data: {
            url: "./index.html"
        }
    };

    event.waitUntil(
        self.registration.showNotification(
            notificationData.title,
            options
        )
    );
});

// Handle notification click
self.addEventListener("notificationclick", (event) => {

    event.notification.close();

    event.waitUntil(
        self.clients.matchAll({
            type: "window",
            includeUncontrolled: true
        }).then((clients) => {

            for (const client of clients) {

                if ("focus" in client) {
                    return client.focus();
                }
            }

            return self.clients.openWindow("./index.html");
        })
    );
});
