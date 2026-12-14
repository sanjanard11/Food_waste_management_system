# FoodSync - Stage 3: Trust & Safety

## 1. Delivery agent tracking (already in your project - Stage 2)
Status flow: Delivery Agent Assigned -> Food Picked Up -> On the Way -> Reached NGO Location -> Delivery Completed.
- Donor assigns an agent after approving an NGO request (donor-dashboard).
- Agent logs in at `delivery-dashboard.html` and updates the status + live location.
- Donor, NGO and Admin press **Track Delivery** to see the timeline, map and ETA.

## 2. Fake USER detection (new)
Every Donor/NGO sign-up gets a risk score (0-100) from these checks:
disposable email domains, test/junk names or emails, keyboard-mash text, invalid or fake phone numbers,
duplicate phone, hidden bot-trap field, form filled in under 3 s, many sign-ups from one network.
- score 35-69 = FLAGGED (can sign in, admin sees a warning)
- score 70+   = UNDER_REVIEW (cannot sign in until admin approves)
- bot trap filled = rejected immediately
Admin: **Trust & Safety Center -> Suspicious Accounts** (Approve / Block). NGO verification cards also show the risk.

## 3. Fake PHOTO detection (new)
Donors must attach a food photo (JPEG/PNG, max 5 MB). Checked for:
exact copy (SHA-256) and near copy (perceptual hash) of another donor's photo, AI-generator / content-credential
metadata, editor software marks, missing camera data, screenshot sizes, blank/blurry images,
and donors with earlier rejected photos.
- score 30-59 = FLAGGED (published, admin warned)
- score 60+   = donation ON HOLD (status PENDING_REVIEW, NGOs not notified) until admin approves
- 3 rejected photos from one donor -> donor account goes under review
Admin: **Trust & Safety Center -> Photo Checks** (Photo OK / Fake).

## Honest limits
This is rule-based screening, not AI image recognition. It cannot prove a photo really shows food or that no
AI tool was used (metadata can be stripped). It sends doubtful cases to a human admin.

## New / changed files
New: `security/*` (detection logic), `UserRiskProfile`, `DonationImageCheck`, their repositories,
`UserRiskService`, `ImageVerificationService`, `SecurityController`, `FakeDetectionTests`.
Changed: Donor/NGO service+controller, FoodDonation(+Service/Controller), register.html, donor-dashboard.html,
admin-dashboard.html, available-food.html, application.properties (upload limits).
New DB tables are created automatically (`ddl-auto=update`). Photos are saved in `uploads/donation-images/`.

## Run
`mvnw spring-boot:run` then open http://localhost:8080/register.html
Admin API: `/api/security/*` (admin token required).
