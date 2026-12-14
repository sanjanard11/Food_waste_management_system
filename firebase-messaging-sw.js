
importScripts("https://www.gstatic.com/firebasejs/10.14.1/firebase-app-compat.js");
importScripts("https://www.gstatic.com/firebasejs/10.14.1/firebase-messaging-compat.js");

firebase.initializeApp({
    apiKey: "AIzaSyDdvWOhnEUl6TKrjx2XYohz71MupDgF8Oo",
    authDomain: "foodsync-64a72.firebaseapp.com",
    projectId: "foodsync-64a72",
    storageBucket: "foodsync-64a72.firebasestorage.app",
    messagingSenderId: "1040452725120",
    appId: "1:1040452725120:web:617c92e322d4a7b7b965"
});

const messaging = firebase.messaging();

// Handle background notifications
messaging.onBackgroundMessage((payload) => {

    console.log("FoodSync background notification:", payload);

    const title =
        payload.notification?.title ||
        "FoodSync - New Food Available!";

    const options = {
        body: payload.notification?.body ||
            "New food has been added. Open FoodSync to view it!",

        icon: "/icon-192.png",

        data: {
            url: payload.data?.url || "/ngo-dashboard.html"
        }
    };

    self.registration.showNotification(title, options);
});

// Handle notification click
self.addEventListener("notificationclick", (event) => {

    event.notification.close();

    const url =
        event.notification.data?.url || "/ngo-dashboard.html";

    event.waitUntil(
        clients.openWindow(url)
    );
});
