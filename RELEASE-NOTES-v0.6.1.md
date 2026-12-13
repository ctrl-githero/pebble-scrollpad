ScrollPad v0.6.1 — short-video remote app for Pebble smartwatches (Time 2 / Round 2)

What's new:
- Settings page (gear icon in the Pebble phone app): like vibration Off / Light (default, gentle 35 ms nudge) / Standard / Strong, with preview vibration on save, persisted on the watch.
- Quiet Time guidance in settings: Pebble apps can't enable Quiet Time, so the page explains Settings > Quiet Time > Notifications Off for immersive scrolling, plus an optional reminder toggle ("Quiet Time off" hint on open; no like vibration while Quiet Time is on).
- One-tap watch launch: tapping the companion notification broadcasts Intent com.caliperman.scrollpad.LAUNCH_WATCH; pair it with a MacroDroid macro (Intent Received trigger -> launch Pebble -> UI clicks 应用/我的应用/ScrollPad/启动应用 -> Home) to open ScrollPad on the watch automatically. Full macro steps in the README. Direct PebbleKit startAppOnTheWatch() gets no callback on Honor Magic V5, hence this route.

Assets: scrollpad-v0.6.1.pbw (watchapp, emery+gabbro) + scrollpad-v0.6.1.apk (Android companion, required). See README for setup.
