<h1 align="center">iOS-Signal-Next</h1>

<p align="center">Adjust the clock, icons and gesture bar on OnePlus and OPPO phones running ColorOS 17.</p>

<p align="center">
  <a href="https://github.com/BeruCrypt02/iOS-Signal-Next/releases"><strong>Releases</strong></a> ·
  <a href="#installation">Installation</a> ·
  <a href="#presets">Presets</a> ·
  <a href="#faq">FAQ</a> ·
  <a href="https://github.com/BeruCrypt02/iOS-Signal-Next/issues">Report an issue</a>
</p>

**0.1.1** · [BeruCrypt02](https://github.com/BeruCrypt02) · `io.github.berucrypt02.iossignalnext`

Choose a winter scene in **About → Appearance** or put a snowflake next to the clock under **Icons → Clock icons → Idle icon**. You can try both in the app before enabling the module.

![Dual SIM with Wi-Fi and a charging bolt inside the battery on the left, and a large 5G label on the right](docs/images/status-bar.svg)

The preview card shows **System UI** in the upper right when connected. Otherwise, it shows the [device's local status](#faq).

## Installation

Designed for **ColorOS 17** on OnePlus and OPPO phones. You need Android 13 or later and a framework that supports **libxposed API 102**. Compatibility varies on other devices and systems.

**ColorOS 16 is experimental.** The 4G/5G and roaming indicators target the OnePlus 15 (PLK110, 16.0.8.302). Check the result on your phone, particularly with dual SIM.

> **Switching from another module?** [Export your presets](#switching-from-the-original-app) first. Only enable one status bar module at a time.

1. Disable any existing status bar module, including KSU overlays. Install the signed iOS-Signal-Next APK.
2. In LSPosed, enable **iOS-Signal-Next**. Select only **System UI** (`com.android.systemui`) in its scope.
3. Restart System UI or reboot the phone. Open **Layout** to check the connection. The restart button at the top right requires root access.
4. Choose a layout for your model in **Presets**, or adjust it in **Layout**. **Signal Next icons** is on by default. Restart System UI after toggling it.

**Updates:** Install a newer APK with the same package name and signing key. Restart System UI once after making your adjustments. Frequent restarts can trigger LSPosed safe mode.

### Switching from the original app

Android installs iOS-Signal-Next as a separate app. You can keep the original installation and its data. Settings and control of previous Community uploads stay with that installation.

1. In the original app, save each layout as a preset and export it as JSON to Downloads. Take screenshots of your other settings.
2. Disable the original module in LSPosed.
3. [Install and enable iOS-Signal-Next](#installation), then reboot. Import your presets, tap **Apply** and restore your remaining switches.

## Layout and icons

Tap or drag the bottom bar to switch between **Layout**, **Icons**, **Presets** and **About**. Tap the current tab to scroll back to the top.

Under **About → Appearance**, choose **Winter** (default), **Ocean**, **Sunset** or **Graphite**. Each palette follows the system light or dark setting. Turn off **Snowfall** to keep the winter scene still. **Reduce effects** pauses snowfall, removes blur and switches tabs and icon settings instantly. You can still swipe between pages and drag the tab indicator. These choices stay in the settings app.

Open **Icons** to change the clock, back link, notifications, network indicators, battery or gesture bar. Tap the back arrow or use the system back gesture to return to your previous scroll position.

### Size and position

| Under Layout | What to adjust |
| --- | --- |
| **Clock** | Set font size and all four margins (0–30 dp) and weight (0–900). Zero keeps the original system value. |
| **Icon size** | Scale all icons together or adjust signal, 4G/5G, Wi-Fi and battery separately (70–130%). The overall and individual scales multiply. The percentage and charging bolt scale with the battery. |
| **Icon spacing** | Set the gaps from signal to Wi-Fi or the large network label, and from each to the battery. Each gap ranges from −3 to 10 dp in 0.1 dp steps. |
| **Icon margins** | Adjust all four margins of the right-hand group in 0.1 dp steps. Increase the top margin to move it down or the right margin to move it left. Bluetooth, alarms, other status icons and dynamic indicators move with signal, Wi-Fi and battery. Internal spacing stays the same. |

Set size before spacing. Drag a slider to preview and tap **Apply** to save. **Reset** restores only the current group; tap **Apply** afterward. If the font size hasn't changed, finish your adjustments and restart System UI once.

### Large 4G/5G label

1. Under **Icons → Signal and network**, enable the large network type label. Disconnect Wi-Fi and use mobile data to see it.
2. Go to **Layout → Icon size → 4G / 5G**, drag the slider and tap **Apply**. In **Icon spacing**, set the gaps to the signal bars and battery separately.
3. For SF Pro, enable the Apple font for 4G/5G under **Icons → Signal and network**. This affects only the large label, which uses the system font by default. Enable custom 4G/5G weight to choose 100–900. Release the slider to save.

### Signal and network

- **Single and dual SIM:** Hide the small 4G/5G labels and roaming R, and control data traffic arrows separately. Four faint dots indicate a missing SIM or no service. Dual SIM shows each line independently.
- **Combined VPN indicator:** Places the key at the lower right of the Wi-Fi icon. With this option on, disconnecting Wi-Fi also hides the VPN indicator.

### Battery and charging

- **SF Pro battery text:** Enable it separately under **Icons → Battery & charging**. The digits inside the horizontal battery and the percentage outside it use SF Pro tabular figures, including while charging. Custom battery weight ranges from 100 to 900. Turning it off restores 400; turning it back on recalls your last value. Presets with display settings can include both the battery and 4G/5G fonts and weights. Layout-only presets keep your font settings.
- **Charging bolt inside the battery:** In system settings, choose the horizontal battery and set the percentage to appear inside it before enabling this option.

### Gesture bar

Disable other navigation bar modules first. In system settings, select gesture navigation and show the bottom bar. Enable the immersive bar under **Icons → Gesture bar**, then restart System UI. It's off by default and needs no extra LSPosed scope.

Adjust the length (40–200 dp) and bottom gap (0–12 dp in 0.1 dp steps). Drag to preview and release to save and update the bar without restarting. **Reset** sets the length to 92 dp and the gap to 2.2 dp. Height stays at 4 dp.

The module reduces the bottom or side navigation inset in app windows to one physical pixel and hides the bar background in landscape. It keeps the system's slide-in, retract and bounce animations, changing only how far the bar follows an upward swipe. Your system's accidental-touch settings determine which full-screen apps require two swipes to go home. Apps and keyboards may still reserve their own space. If the bar overlaps buttons, turn the option off and restart System UI.

### Clock and icons

- **Icon after the clock:** Choose silent and vibrate separately. If your saved settings have the old combined option enabled, both start selected. Only one icon appears, in this order: Focus mode, Do Not Disturb, silent, vibrate, alarm, headphones, NFC, Bluetooth, your chosen icon, location. Unchecked states are skipped.
- **Automatic location icon:** On by default, with its own switch. When the slot is free, the location icon follows the clock margins. If another icon fills the slot, the module hides any duplicate location icon on the clock side. The system still controls the original right-side icon and visibility under Live Alerts. The module never reads your coordinates.
- **Idle icon:** Choose Snowflake, Pine, Peaks, Heart, Star, Personal, Work, Sleep, Driving, Gaming or Airplane. Select **Off** to leave room for location. The **Layout** preview shows your choice.
- **Focus mode:** Off by default. Icons respond to active Android bedtime and driving rules, ColorOS driving notifications and game mode. A regular Do Not Disturb schedule won't trigger the sleep icon.
- **iOS-style icons and animation:** The vector location arrow, muted bell and vibrating phone scale with the clock font. The bell has a gap on each side of the slash. Do Not Disturb, alarm and headphones use [status icons from Apple's iPhone User Guide](https://support.apple.com/en-us/guide/iphone/iphef7bb57dc/ios). Icons match the clock's color and opacity and crossfade when they change. You can disable the style and animation separately.
- **Colored clock background:** Off by default. Screen recording (red) takes priority over calls (green), then navigation (blue). ColorOS recording follows `recorder_status`; red stays while paused and clears when recording ends. Call and navigation detection depends on ongoing notification categories, so apps that omit them may go undetected. The module never reads notification text.

### Status bar back (experimental)

Enable **Icons → Status bar back** (off by default). For example, open a browser from WeChat, then open Taobao from the web page. Tap **◀ Browser** to return to the page, then **◀ WeChat** to return to the chat. Swiping down, long presses and multi-finger gestures won't trigger a return.

- **App links:** When enabled, the back label appears for cross-app links with an identifiable source. If Live Alerts opens a link, the label returns you to the app you were using beforehand. If the ColorOS source callback is unavailable, the module checks new tasks, window launches and page changes in the destination task.
- **Settings and notifications:** Opening system settings and tapping notifications are separate triggers, both on by default. After a notification in the shade or a banner takes you to another app, tap the name left of the clock to go back.
- **Multiple steps:** The module keeps up to eight steps in memory. Each tap checks the current app and target task. The next label appears only after a successful return. Going home, opening Recents, locking the screen, switching users or letting the label auto-hide clears the chain. If a task expires, the module won't skip it or relaunch the app.
- **Left margin:** The label starts near the left edge with a small gap around rounded corners and cutouts. Add 0–30 dp to move it right (default 0). It uses free space left of the clock first, moving the clock right only as needed. The original clock margin returns when the label disappears.
- **Appearance and timing:** Tap the settings preview to see the animation. Adjust font size and weight, arrow size, minimum gap to the clock, vertical offset, animation duration (default 280 ms) and auto-hide delay (default unlimited). The Apple font covers Latin letters and digits; Chinese uses the system font. With limited space, the label shortens, shows only the arrow or disappears.
- **App rules:** Select and save apps in the blocklist to hide the label when entering or leaving them. Search the current user's launchable apps by name or package. Saving converts matched legacy names to package rules. Unmatched rules remain until unchecked. Enter one alias per line, for example `Bilibili=Bili`. Package names also work. These rules stay on the device and aren't shared in presets.
- **Troubleshooting:** After reproducing a problem, go to **About → Diagnostics → Collect now** and find **Status bar back** in the report. With the listener active, you can check return availability, label position, the source callback and the last decision. Manual collection includes caught exceptions. The module keeps no app-switch history and omits the blocklist and aliases from diagnostics.
- **Scope:** Only separate full-screen tasks on the main display for the same user qualify. Shared or cleared tasks, split screen, user changes and incompatible system interfaces prevent a return. The app and system determine whether the original page survives. The module follows task changes using only the **System UI** scope.

### Left-side notifications

- **Position:** Notification icons and counts follow **Clock** margins even when size matching is off. Top and bottom margins shift them vertically, the left margin moves the group and the right margin adjusts the gap after the clock.
- **Hide app icons:** Hides app notifications only in the main status bar. The notification shade and icon after the clock stay visible. Turning this off restores the previous sizing.
- **Match the clock size:** Off by default and independent of the icon after the clock. Scale notification icons to 70–130% of the clock font size. The default 100% matches the previous behavior. Release the slider to save or use the plus and minus buttons for 1% steps. Turning it off keeps your last scale. **Reset** returns to 100%. Shapes and colors stay unchanged.

## Presets

Choose a layout in **Presets** and tap **Apply**. Select which layout and display settings to use (all by default), then confirm. The app backs up your current layout before each change. Restore any of the last five backups in **Mine**.

| Tab | What you can do |
| --- | --- |
| **Featured** | Browse administrator picks. An updated preset needs a new recommendation. |
| **Community** | See presets for your model first. Compare previews, uses and favorites. When uploading, enter a public nickname or leave it blank to appear as Anonymous. |
| **Mine** | Save your layout, import or share JSON, and manage uploads. Keep up to 30 favorites and 30 local presets. |

A preset has 19 layout values for the clock, icon sizes, spacing and margins. Full local and imported presets also include 25 display settings. Community checks server support before publishing those settings. Older servers receive only the layout values. Missing fields in older presets, such as 4G/5G size, keep their current device values. Live status stays on the device.

Saving or importing a preset never uploads it. Community uses the external service at `www.aiexile.top` by default. Before sharing publicly, check the preset name, nickname, model, system version and display density. Winter icons stay in local presets and JSON files. A Community upload with one of these icons sets **Idle icon** to **Off** for compatibility. See [Sharing presets and the JSON format](presets/README.md).

## FAQ

**Why is 4G/5G missing from the preview?**

Enable the large network label and use mobile data. The label hides on Wi-Fi, when the system can't identify the network type or when Live Alerts needs space. Depending on what the system reports, you may see 4G, 4G+, 5G, 5G+ or 5GA.

**How does local device status differ from System UI?**

**System UI** mirrors the status bar and its visible small icons. Local status uses only the information Android exposes to the app. Dual SIM, network type, notification icons and battery level may differ from the status bar. The preview updates only in the foreground, never reads notification text and never uploads preview data. Without an LSPosed connection, you can preview **Icons** changes but can't save them.

**Why can't I edit an earlier upload?**

Each installation generates a random credential. You can manage its uploads under **Mine**, even with a blank nickname. Clearing app data, uninstalling or changing phones removes that access. You can't claim, edit or delete old anonymous uploads without a linked credential. Ask an administrator to remove them.

**Why haven't the icons changed after installation?**

Check the LSPosed scope, safe mode and **Signal Next icons**. After restarting System UI, go to **About → Diagnostics → Collect now** to check the connection and feature compatibility. Reports stay on your device unless you share them.

**Why did I see a runtime protection warning?**

The module tries to show a warning when a safeguard activates. **Layout** shows paused features, the reason and a retry option. Your settings stay intact. Collect diagnostics first, then check recent changes or conflicting modules. Restarting System UI triggers a fresh check.

- **Startup:** The module checks the last 20 seconds of main System UI process exits since boot. Three consecutive Java crashes, native crashes or application-not-responding events (ANRs) recorded by Android disable UI changes for that launch. Diagnostics remain available. Manual restarts, system reclamation and unknown exits break the streak. Missing records or read timeouts can affect detection. This safeguard works independently of LSPosed safe mode.
- **Individual features:** Three exceptions of the same type at the same point within five seconds pause the affected feature and any required dependencies. Unmatched interfaces and normal icon changes don't count.
- **Layout:** An adjustment pauses if it changes the same property on the same view at least 48 times over at least 1.5 seconds, with no gap over 100 ms. Ordinary redraws don't count. Applying a new layout resets the counter.

**How do I capture an intermittent problem?**

Open **About → Diagnostics → Collect now** when the problem occurs, before restarting System UI. Wait for the scan to finish, then export the diagnostic ZIP. Include the time and the steps leading up to the problem in your [issue report](https://github.com/BeruCrypt02/iOS-Signal-Next/issues).

- **Diagnostic ZIP:** Includes the report at collection time (`report.txt`), the last five module startups at export time (`startup.txt`) and a copy of this module's startup logs sent to LSPosed (`lsposed.txt`). It requires no root access and excludes the System UI APK. TXT export and copying give you only the report text. The full compatibility package also includes the System UI APK and its splits.
- **Startup records:** Once System UI obtains the application context, it sends module entry and initialization results to the app for local storage. Records may be missing if the module fails to load, startup stops early or the system restricts delivery. An entry alone doesn't prove a crash. After an upgrade, restart System UI to record the new version's startup.
- **Original LSPosed logs:** The module can't read the full framework log. To investigate load failures or module conflicts, export the log from LSPosed and check for personal information and other modules' data. In **Diagnostics**, attach the original ZIP, LOG or TXT file. The app includes it unchanged in the next ZIP export only. It warns and skips unreadable files or files over 8 MiB. Clearing the local report also removes startup records and log copies, leaving the framework originals intact.

<details>
<summary>Reading the diagnostic report</summary>

- **Runtime events:** The app and System UI each keep the last 160 changes, covering settings, signal and network switches, Wi-Fi, VPN, charging, icons, the clock, previews, presets and update checks. Times use the device clock. Signal level `-1` means unknown; `-2` means no SIM or no service.
- **Display changes:** Separate histories hold 20 clock and location icon events, 20 network and network type source events, and 64 large network label events. Location entries describe the icon after the clock, the native icon's screen position and clipping, without geographic coordinates. For flicker, match timestamps and view IDs across network callbacks, pre-draw conditions, widths and reasons for skipping a draw. A submitted draw means the module called the canvas; system animations, parent views and other modules may still affect the result.
- **Missing network label on mobile data:** In the network recheck, inspect the default network, concurrent Wi-Fi detection and sample time. Look for Wi-Fi on the same row, reserved Wi-Fi space or insufficient width for that view. The default network reflects what System UI saw when sampled. Recent large-label records show the last pre-draw and draw for each view, with consecutive counts. The system may reuse a frame, so a missing draw callback alone doesn't prove the label disappeared.
- **View and font details:** Check measured size, position, margins, visibility, opacity and scale for status bar views. The report lists font loading for the network label and battery, last draw or current paint parameters, and resource match counts. The clock has its own last 48 changes and latest entry per category, timed in milliseconds before collection.
- **Exceptions:** Each process keeps the last 10 groups of caught exceptions with stack traces, cause chains and suppressed exceptions, omitting messages. Matching types at the same location share a counter. Long entries flag omissions or truncation. The app also saves the last uncaught Java exception it captured. Exit reasons depend on available system records. A stack trace from before a System UI crash may be unavailable.
- **Retention and privacy:** Runtime events roll over in memory and disappear when the process ends. The app keeps only the latest report. **Clear** removes app records and asks System UI to clear module records. Exported files and system exit records remain intact. The app never uploads reports automatically or collects notification text, network names, IP addresses or device serial numbers for them.

</details>

**How do I check for updates?**

Go to **About → Check for updates**. For private releases, tap **About → Releases** and sign in to [GitHub](https://github.com/BeruCrypt02/iOS-Signal-Next/releases) with an account that has repository access. The app stores no GitHub credentials.

Automatic checks can find only public, stable releases of iOS-Signal-Next. The app checks on cold start and the first time you return on a new day. Each new version prompts once.

## Local development

Open the project in Android Studio or use JDK 21 or later, Android SDK 37.2 and Build Tools 37.0.0. On Linux or macOS, run:

```bash
./gradlew :app:assembleDebug :app:check
```

On Windows, use PowerShell:

```powershell
.\gradlew.bat "-Pandroid.overridePathCheck=true" :app:assembleDebug :app:check
```

`:app:check` runs the status bar, slider, preset and release tests, lint and the debug APK resource checks. Find the debug APK at `app/build/outputs/apk/debug/app-debug.apk`. Use debug builds for local development.

`:app:assembleRelease` produces an unsigned, R8-optimized APK. The release settings panel checks the installed package and signing certificate before it opens. This helps identify repackaged builds. It cannot prevent changes to the public source. The check runs only in the settings app, so System UI never depends on a package lookup for this check.

Pass `-PsystemUiApk=<path>` to check System UI resource names or `-PstyleReferenceApk=<path>` to compare against a reference overlay APK. Expect differences from older references for the no-SIM icon and for dual SIM when the primary SIM has no service.

### Publishing a tagged release

The [release workflow](.github/workflows/release.yml) builds the APK when you push a release tag and verifies its signing certificate. Use the same private key for each update. Keep the keystore and passwords out of Git. Configure these repository secrets under **Settings → Secrets and variables → Actions**:

| Secret | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Release keystore (e.g. `.p12`) encoded as one line of Base64 |
| `ANDROID_STORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Release key alias if the keystore holds multiple private keys |
| `ANDROID_KEY_PASSWORD` | Private key password if different from the keystore password |

Increment `versionCode` and update `versionName` in `app/build.gradle.kts`. Commit and push the version and workflow changes, then tag that commit. The tag must match the APK version. For example, for `0.1.1`:

```bash
git tag v0.1.1
git push origin v0.1.1
```

After verifying the signing certificate, the workflow publishes the APK and release notes directly to GitHub Releases. To retry an unpublished tag, open **Actions → Release iOS-Signal-Next → Run workflow** on `main` and enter the existing tag. The workflow builds the tagged source.

For custom release notes, use `git tag -a` and put a blank line between the title and the Markdown body. Without a body, the workflow lists non-merge commit titles since the previous release tag.

## Source and licenses

- Source base: [AieXile/iOS-Signal v5.0.42](https://github.com/AieXile/iOS-Signal/tree/v5.0.42). Check permissions for the original code, fonts and artwork before redistributing a build.
- The Liquid Glass navigation, buttons, switches, sliders and scroll-edge effects build on [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) and its examples under the [Apache 2.0 license](app/src/main/assets/licenses/AndroidLiquidGlass.txt).
- [OShin](https://github.com/suqi8/OShin) inspired the clock settings. [Markwon](https://github.com/noties/Markwon) renders the in-app release notes.
