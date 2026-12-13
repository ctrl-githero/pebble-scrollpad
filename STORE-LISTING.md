# Pebble Store listing — ScrollPad

**Title:** ScrollPad

**Tagline:** Swipe short videos from your wrist

**Description (paste into store):**

ScrollPad turns your Pebble into a remote for short-video apps — Douyin, TikTok, Instagram Reels, YouTube Shorts and more. Prop your phone up and scroll hands-free from your wrist:

• Swipe up / down — next / previous video
• Tap — pause / play
• Double-tap — like
• Up / Down buttons — volume, with an on-screen volume bar

Works over Bluetooth. No Wi-Fi, no IP address, no pairing code.

⚠️ IMPORTANT — Android companion app required (free):
This watchapp needs the ScrollPad companion app on your Android phone to work. It is not on the Play Store — download the APK from GitHub Releases:
👉 https://github.com/ctrl-githero/pebble-scrollpad/releases/download/v0.5.0/scrollpad-v0.5.0.apk

Setup (2 minutes):
1. Download and install the companion APK from the GitHub Releases link above.
2. Open ScrollPad on your phone and follow the built-in setup wizard:
   - Allow restricted settings (App info → ⋮ → Allow restricted settings)
   - Enable the ScrollPad gesture service in Accessibility settings
   - Exempt ScrollPad from battery optimization
   - Allow notifications
   - Honor/Huawei: allow auto-start / background activity in Startup management
3. Open a short-video app on your phone, open ScrollPad on your watch, and swipe.

Why accessibility? The companion uses Android's accessibility service only to inject swipe/tap gestures into the video app — it does not read your screen content. It listens only on your phone itself (127.0.0.1); nothing is exposed to your network.

Android only (no iOS). Companion UI in English and Chinese, following your phone language.

Source code: https://github.com/ctrl-githero/pebble-scrollpad

**Platforms:** Pebble Time 2, Pebble Round 2 (touch required)
**Category suggestion:** Remote / Tools
**Screenshots:** screenshots/scrollpad-v0.5.0-emery.png, screenshots/scrollpad-v0.5.0-gabbro.png
**Icon:** screenshots/logo.png

Credits: architecture inspired by Pebble Mouse by TheBart91 (MIT) — https://github.com/TheBart91/pebble-mouse
