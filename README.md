# Stillpoint 無為 — Native Android Mindfulness Chime

A serene, battery-friendly native Android app (Kotlin + Jetpack Compose) that plays a warm, organic meditation chime randomly around your chosen interval—with full control over active listening hours, days of the week, quiet blocks, one-tap pauses, Do Not Disturb respect, and Light (Washi) / Dark (Sumi-Ink) themes.

## Build & Install Without Android Studio (GitHub Actions)

1. **Create a new GitHub repository** (e.g., `stillpoint`) — public or private both work.
2. **Upload all files from this zip** into the root of that repository (make sure the `.github/workflows/build-apk.yml` file is included).
3. Open the **Actions** tab in your GitHub repository.
   - The **Build Stillpoint APK** workflow runs automatically on push (or click **Run workflow**).
4. Wait ~2–3 minutes for the green checkmark, click the completed run, and download the **Stillpoint-WuWei-APK** artifact.
5. Unzip it on your Android phone and tap **`app-debug.apk`** to install (Android will prompt you to allow installing from your browser/Files app once).

## Recommended Phone Settings (1-Time Setup)

- **Exact Alarms:** If prompted inside Stillpoint, tap **Allow** so chimes wake accurately even when your phone is locked in your pocket.
- **Battery Optimization:** Go to *Settings → Apps → Stillpoint 無為 → Battery → Unrestricted* so Android Doze mode never delays your chime.
- **Test It Right Away:** Tap **Test Alarm (5s)**, lock your phone screen immediately, and listen for the chime five seconds later.
