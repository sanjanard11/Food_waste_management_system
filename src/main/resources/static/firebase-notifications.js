
const firebaseApp = firebase.initializeApp({
    apiKey: "AIzaSyDdvWOhnEUl6TKrjx2XYohz71MupDgF8Oo",
    authDomain: "foodsync-64a72.firebaseapp.com",
    projectId: "foodsync-64a72",
    storageBucket: "foodsync-64a72.firebasestorage.app",
    messagingSenderId: "1040452725120",
    appId: "1:1040452725120:web:617c92e322d4a7b7b965"
});

const messaging = firebase.messaging();

const API = "http://localhost:8080/api";

// Enable FoodSync notifications
async function enableFoodSyncNotifications() {

    try {
        const ngoId =
            localStorage.getItem("ngoId") ||
            sessionStorage.getItem("ngoId");

        if (!ngoId) {
            alert("Please login using your NGO account.");
            return;
        }

        if (!("Notification" in window)) {
            alert("This browser does not support notifications.");
            return;
        }

        const permission = await Notification.requestPermission();

        if (permission !== "granted") {
            alert("Please allow notifications for FoodSync.");
            return;
        }

        // Register service worker
        const registration =
            await navigator.serviceWorker.register(
                "/firebase-messaging-sw.js"
            );

        // Generate Firebase device token
        const token = await messaging.getToken({
            vapidKey: "BFyLTlOPXB7ovajhRxzqrue0G1VMp2QXQKDq7uR3-cga1xwq_wxI-3obsVFhEvkVazeHxEuvhOShc1wy9W6Q-hA",
            serviceWorkerRegistration: registration
        });

        if (!token) {
            throw new Error("Firebase token generation failed.");
        }

        // Save token in NGO database
        const response = await fetch(
            `${API}/ngos/${ngoId}/fcm-token`,
            {
                method: "PUT",
                headers: {
                    "Content-Type": "application/json"
                },
                body: JSON.stringify({
                    fcmToken: token
                })
            }
        );

        const result = await response.json();

        if (!response.ok) {
            throw new Error(result.message || "Token registration failed");
        }

        alert("FoodSync notifications enabled successfully!");

        console.log("Firebase token registered successfully.");

    } catch (error) {
        console.error("Firebase notification error:", error);

        alert("Notification setup failed: " + error.message);
    }
}

// Receive notifications while dashboard is open
messaging.onMessage(async (payload) => {

    console.log("FoodSync notification received:", payload);

    const title =
        payload.notification?.title || "FoodSync";

    const body =
        payload.notification?.body || "New food donation available!";

    if (Notification.permission === "granted") {
        const registration =
            await navigator.serviceWorker.ready;

        await registration.showNotification(title, {
            body: body,
            icon: "/icon-192.png"
        });
    }
});

window.enableFoodSyncNotifications =
    enableFoodSyncNotifications;
