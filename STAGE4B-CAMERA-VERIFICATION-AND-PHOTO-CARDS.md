# Stage 4B - genuine camera photos accepted + real photo beside each Available Food card

## Why genuine photos were being rejected (all fixed)
1. A photo you had only VERIFIED earlier (or re-took) but never submitted counted as a "duplicate" of itself.
   Now only photos that were really submitted with a donation count as duplicates.
2. Near-duplicate rule was too strict (8 of 64 bits). Now: practically identical to another donor's photo (<= 3 bits) = rejected;
   somewhat similar (<= 8 bits) = admin is told, the photo is still accepted.
3. Food check was too strict (needed 70 % "Food"-type labels). Now >= 50 % accepts; a weaker result, or only plates/bowls recognised,
   is ACCEPTED with a quick admin check (never "fake"). Many Indian words added (ragi, sambar, palav, chapati, dosa, idli, biryani, thali ...)
   and Google object detection is used as well as labels.
4. "C2PA / content credentials" in a file was treated as AI-generated. Modern phones sign REAL photos this way, so it is no longer a flag.
   Only explicit AI signatures count; "AI-assisted edit" is only a mild note.
5. Camera frames were low resolution (640x480 default). The camera now asks for up to 1920x1080 and the photo is sent as a 1600 px JPEG
   (always under the 5 MB limit). Large gallery photos are shrunk instead of refused.
6. A live camera capture that Google finds online is sent to admin review (could be a photo of a screen); a gallery file found online is refused.

## What the verification does and does not prove
- Proves: the picture contains food (Google Vision), is not an obvious screenshot, is not a copy of a submitted donation photo.
- Does NOT prove: that it was taken by this donor / with this camera, or that it is not AI-generated.

## Available Food page
Existing page kept (navigation, search, refresh, status, filters, edit/cancel/request). Each card now shows the donor's real uploaded photo
beside the details (stacked on phones); click the photo for a large preview. No photo -> neutral "No photo uploaded" box. Emoji removed from cards.
Photos only exist for donations created with the camera form after this fix; older donations show the neutral box.
