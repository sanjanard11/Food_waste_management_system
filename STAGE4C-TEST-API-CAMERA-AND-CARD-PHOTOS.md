# Stage 4C - only two changes

## 1. test-api.html (Donate Food)
Same camera + verification code as donor-dashboard.html (copied from it, not a second implementation):
Open Camera (permission asked by the browser, back camera, up to 1920x1080) -> Capture Photo -> preview -> Retake -> Verify Photo
(POST /api/donations/verify-image) -> Submit Donation (POST /api/donations/with-image with the verificationId).
Submit stays disabled until the photo is verified. Existing form fields, Result box and "View Donations" list are unchanged.
Needs a donor login (the page shows who is signed in).

## Why a real camera photo could still be refused (fixed)
- A live camera frame is never rejected as a "near duplicate" any more (only an identical file, or a re-saved gallery copy, is a duplicate).
- A server problem while checking is now shown as "Verification Error (HTTP ...)", not as a fake-image verdict.
- (Earlier fixes kept) lenient food check for Indian dishes, C2PA is not AI, HD capture shrunk to 1600 px, unsubmitted photos never count as duplicates.
Vision still cannot prove a photo is genuine or not AI-generated; it only says whether food is present.

## 2. available-food.html
Original page restored; ONLY change: each card shows the exact photo uploaded for that donation (imageUrl from /api/donations),
above the existing details, click = larger preview; neutral "No photo uploaded" box if none; the emoji is gone from cards.

Open the pages through the running app: http://localhost:8080/available-food.html and http://localhost:8080/test-api.html
(the copies in the project root are not served by Spring; they were updated too so they match).
