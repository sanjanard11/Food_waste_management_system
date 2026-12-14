# FoodSync - Stage 4: Food photo verification (Google Vision) + live GPS tracking

## A. Add Food flow (donor dashboard -> Add Food form)
1. Fill food name, quantity, prepared time, expiry time, pickup location (tap "Use my GPS" at the pickup place for an exact map pin).
2. Press **Open Camera** -> allow camera permission -> **Capture Photo** (or "Upload from gallery", which is marked "not captured live").
3. Preview appears -> press **Verify Photo**.
4. Server checks, in order: real JPEG/PNG -> duplicate of an earlier donation photo -> **Google Cloud Vision** (food? screenshot/document? found online?) -> local risk score.
5. Messages shown: "Verified Food Image", "Image Verification Failed", "Please Capture a Real Food Image", "Duplicate Image Detected".
6. The **Submit** button stays disabled until the photo is verified. A failed photo never creates a donation and nobody is notified.
7. Doubtful photos (Google unsure / Google unreachable / high local risk) let the donor submit, but the donation is held (PENDING_REVIEW) until the admin approves the photo in the Trust & Safety Center.
Verified donations appear on the NGO "Available Food" page with their photo.

API: `POST /api/donations/verify-image` (multipart: image, captureSource) -> `POST /api/donations/with-image` (needs verificationId).

## B. Google Cloud Vision setup (required for real food recognition)
1. Open https://console.cloud.google.com and select project `foodsync-64a72` (your Firebase project).
2. APIs & Services -> Library -> enable **Cloud Vision API** (billing must be enabled; the first 1,000 units/month are free).
3. Easiest: Credentials -> Create API key -> restrict it to "Cloud Vision API" and paste it in
   `application.properties`: `foodsync.vision.api-key=YOUR_KEY`
   (If left empty, the Firebase service-account file is used; its service account needs permission to use Vision.)
4. If Google cannot be reached, `foodsync.vision.fallback=review` holds the donation for admin review (never auto-approves);
   `foodsync.vision.fallback=block` refuses the photo instead.

## C. What the verification can and cannot prove
- CAN: the picture contains food (Google labels), is not an obvious screenshot/document, is not a copy of another donation photo, is not found as an identical image on the web.
- CANNOT: prove a camera was used (the browser reports CAMERA/GALLERY; the server cannot verify it), prove who took it, or detect AI-generated images. Only metadata markers (C2PA / "trainedAlgorithmicMedia") are checked.

## D. Live GPS tracking
- Agent (delivery-dashboard): after "Picked Up"/"On the Way" the page asks to share live location; or press "Grant Permission & Share Live Location".
  Uses the browser Geolocation API `watchPosition`, sends real coordinates to `PUT /api/deliveries/{id}/location` (throttled), resumes after page reload,
  handles permission denied / GPS unavailable / timeout / network errors, and stops automatically when the delivery is completed.
- Donor, NGO, Admin and the agent: **Track Delivery / View Live Map** -> Leaflet + OpenStreetMap map refreshing every 5 s with
  pickup pin, NGO drop-off pin, live agent pin, a road route (OSRM) and a live/delayed GPS signal line. No fake or hard-coded positions are ever drawn.
- Drop-off point: the NGO opens Track Delivery and presses "Set drop-off to my current location" (or the address text is looked up on OpenStreetMap).
- Status steps: Assigned/Pickup Pending -> Picked Up -> On the Way -> Reached NGO -> Delivered.
- The browser only gives GPS/camera on http://localhost or HTTPS.

## E. Run
`.\mvnw.cmd spring-boot:run` -> http://localhost:8080 . New columns are added to MySQL automatically.
