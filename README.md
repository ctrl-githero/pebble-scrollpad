# ScrollPad

![ScrollPad logo](screenshots/logo.png)

Control short-video apps (Douyin, TikTok, Instagram Reels, YouTube Shorts, …) from your Pebble watch. Swipe on the watch to flip videos, tap to pause, double-tap to like, and use the physical buttons for volume — no need to touch the phone.

![ScrollPad on Pebble Time 2](screenshots/scrollpad-v0.5.0-emery.png) ![ScrollPad on Pebble Round 2](screenshots/scrollpad-v0.5.0-gabbro.png)

## Features

- **Swipe up / down** on the watch — next / previous video
- **Tap** — pause / play
- **Double-tap** — like (with a heart flash and a short vibration)
- **Up / Down buttons** — phone volume, with an on-screen vertical volume bar overlay (long-press to repeat)
- Works over Bluetooth — no Wi-Fi, no IP address, no pairing code
- Companion app UI in English or Chinese, following your phone language
- Keep-alive foreground service so aggressive OEM battery managers don't kill it mid-scroll

## Compatibility

- Watch: Pebble Time 2 (emery) and Pebble Round 2 (gabbro) — touch required
- Phone: Android (accessibility service required)

## Install

> **Android companion app required.** ScrollPad is two parts: this watchapp plus a free Android companion app. The companion is not on the Play Store — download the APK from the **[GitHub Releases](../../releases)** page of this repository. Android only (no iOS).

1. Download `scrollpad-v0.5.0.apk` from **[GitHub Releases](../../releases)** and install it on your Android phone.
2. Open ScrollPad on the phone and follow the **setup wizard**:
   1. Allow restricted settings (App info → ⋮ → *Allow restricted settings*) — Android blocks accessibility for sideloaded apps until you do this
   2. Enable the **ScrollPad gesture service** in Accessibility settings
   3. Exempt ScrollPad from battery optimization
   4. Allow notifications (for the keep-alive service)
   5. On Honor/Huawei: in Startup management, turn off auto-management and allow auto-start / associated start / background activity
   - Also lock ScrollPad in Recent apps.
3. Install the **watchapp** (`scrollpad-v0.5.0.pbw`) via the Pebble app.
4. Open a short-video app on the phone, open ScrollPad on the watch, and swipe.

## How it works

Watch gesture → Bluetooth → Pebble phone app (pkjs) → http://127.0.0.1:18765 (phone-local) → companion app → accessibility gesture.

The companion listens only on the phone's loopback interface; nothing is exposed to your LAN or the internet. The accessibility service only injects gestures — it does not read screen content.

## Build

- `watch/` — Pebble C watchapp + PebbleKit JS (`pebble build`)
- `android/` — companion app (plain Java, no external dependencies)

## Credits

ScrollPad's architecture was inspired by [Pebble Mouse](https://github.com/TheBart91/pebble-mouse) by TheBart91 (MIT) — in particular the approach of routing watch commands through PebbleKit JS to a phone-local channel, where an Android accessibility service injects the gestures. Thanks for open-sourcing it.

## License

MIT © CaliperMan

---

## 中文说明

ScrollPad 让你用 Pebble 手表遥控手机上的短视频 app（抖音、TikTok、Instagram Reels、YouTube Shorts 等）：手表上滑/下滑翻视频，点按暂停/播放，双击点赞，上下实体键调音量。走蓝牙，不需要 Wi-Fi 和 IP。

**兼容**：Pebble Time 2 / Round 2（需触屏）；安卓手机（需无障碍服务）。

**安装**：伴侣 APK 不在应用商店，从本仓库 **GitHub Releases** 页面下载安装；打开后按「首次设置」向导五步走完（解除受限制设置 → 开无障碍 → 电池不受限 → 通知权限 → 启动管理，另在最近任务里锁定）；再通过 Pebble app 装手表包。伴侣界面按手机语言自动中英切换。

**原理**：手表手势 → 蓝牙 → Pebble app 内插件 → 手机本机回环通道 → 伴侣 app 无障碍手势。服务只监听本机，不暴露到局域网；无障碍只注入手势，不读取屏幕内容。

**致谢**：ScrollPad 的架构灵感来自 TheBart91 的 [Pebble Mouse](https://github.com/TheBart91/pebble-mouse)（MIT）——尤其是经 PebbleKit JS 把手表指令转到手机本机通道、再由安卓无障碍服务注入手势的做法。感谢开源。
