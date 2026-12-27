# SizeFit — Offline Photo, PDF & Video Compressor (Android)

**SizeFit** is a 100% offline-first Android utility built with **Kotlin + Jetpack Compose (Material 3)** for compressing and converting images, PDFs, and videos with signed Ads Center routing for **Google AdMob and Yandex**.

All file processing runs strictly on-device — zero backend, zero server costs, maximum privacy.

- **Package name / `applicationId`:** `com.interhost.sizefit`
- **Min SDK:** 24 (Android 7.0)
- **Target / Compile SDK:** 36 (Android 16)
- **Languages:** English (`en`), Russian (`ru`), Kazakh (`kk`) + in-app language switcher
- **Tech stack:** Kotlin 2.1.20, Jetpack Compose BOM 2025.04.01, AGP 8.10.1, Gradle 8.13, Media3 Transformer 1.5.1, DataStore Preferences, Google Mobile Ads (AdMob), Google UMP (GDPR), Google Play In-App Review

---

## Features

1. **Compress Image to Exact Size (KB / MB)**
   - Supports `JPG`, `PNG`, `WebP`, `HEIC` inputs → outputs `JPEG`, `WebP`, or `PNG`
   - Binary-search lossy quality + progressive downscaling so output reliably fits target KB/MB
   - One-tap service presets: **eGov (≤2 MB)**, **Resume / Email (1 MB)**, **WhatsApp (300 KB)**, **Passport 3×4 (200 KB)**
   - Interactive **Before / After** split-slider preview
   - Free batch limit: 3 photos; 4+ photos unlocked via **Rewarded Ad**

2. **Images → PDF**
   - Combine multiple images into a single lightweight PDF (`A4` or `Fit Image`)
   - 3 compression presets (`Small` / `Balanced` / `High`)
   - Reorder images (`↑` / `↓`) before exporting

3. **Compress PDF**
   - Shrink eligible embedded images offline with PDFBox while preserving the original PDF page objects
   - Shows page count and before → after size savings

4. **Merge PDF**
   - Combine 2+ PDFs without rasterizing pages

5. **Compress Video (Offline MP4)**
   - Powered by **AndroidX Media3 Transformer** (H.264 / AAC)
   - Presets: **720p (Balanced)** and **480p (Smallest)**
   - Saves directly to `Movies/SizeFit`

6. **Incoming Share Intent (`Share → SizeFit`)**
   - Receives single or multiple images (`image/*`) and PDFs (`application/pdf`) directly from Gallery, WhatsApp, Telegram, or Files

7. **History & Space Saved Counter**
   - Persisted locally in DataStore Preferences

8. **Monetization & Compliance (INTERHOST Ads Center)**
   - **Single routing source of truth:** all placements (`banner_home`, `interstitial`, `rewarded`, `app_open`) are routed exclusively through `kz.interhost.ads.core.Interhost` using the registered `AdMobInterhostAdapter` — no hardcoded parallel AdMob banner
   - **Signed remote config:** `AdsCenter.start(this)` fetches and verifies the Ed25519-signed config (`sizefit`, revision 2+) from `ads.24test.kz`
   - **Banner Ad** anchored cleanly at bottom (`BannerAdBar.kt`) via `Interhost.bindBanner` / `Interhost.unbind`
   - **Interstitial Ad** after completing a task via `Interhost.showInterstitial` (cooldown & daily limits controlled by Ads Center)
   - **Rewarded Ad** via `Interhost.showRewarded` for:
     - Unlocking unlimited batch processing (4+ photos)
     - Enabling **24h Ad-Free Mode** (`Interhost.setPremiumState(true)`)
   - **Remove Ads Forever** UI entry point (ready for Google Play Billing product ID)
   - **Google UMP SDK** GDPR/EEA consent manager registered with `Interhost.consent(...)`
   - **Google Play In-App Review** triggered once after 3 completed tasks
   - **Debug diagnostics:** `Interhost.diagnostics()` is shown on the home screen in debug builds only

---

## Project Structure

```text
app/src/main/java/com/interhost/sizefit/
├── SizeFitApplication.kt          # AdMob initialization & preload
├── MainActivity.kt                # Navigation, locale wrapper, Share Intent, UMP, Review
├── ads/
│   ├── AdConfig.kt                # AdMob unit IDs & monetization constants
│   ├── AdManager.kt               # Interstitial / Rewarded loader & cooldown logic
│   ├── BannerAdBar.kt             # Policy-safe Compose banner container
│   └── ConsentAndReview.kt        # UMP consent, In-App Review, locale wrap, findActivity()
├── engine/
│   ├── ImageCompressor.kt         # EXIF-aware binary-search + downscale compressor
│   ├── PdfEngine.kt               # Images→PDF, Compress PDF, Merge PDF
│   └── VideoCompressor.kt         # Media3 Transformer offline MP4 compressor
├── model/
│   └── Models.kt                  # Screen, presets, formats, history models
├── ui/
│   ├── theme/Theme.kt             # Material 3 Light/Dark palette
│   └── screens/
│       ├── HomeScreen.kt          # Tool cards, lang switcher, ad-free 24h, history
│       ├── CompressImageScreen.kt
│       ├── ImagesToPdfScreen.kt
│       ├── CompressPdfScreen.kt
│       ├── MergePdfScreen.kt
│       ├── CompressVideoScreen.kt
│       └── ResultSection.kt       # Savings card + interactive Before/After slider
└── util/
    ├── FileUtils.kt               # MediaStore save + FileProvider share
    └── HistoryStore.kt            # DataStore persistence
```

Localized strings:
- `app/src/main/res/values/strings.xml` (English)
- `app/src/main/res/values-ru/strings.xml` (Russian)
- `app/src/main/res/values-kk/strings.xml` (Kazakh)

---

## Build Instructions

Requires **JDK 21** (or 17+), **Android SDK 35**, and **Gradle 8.13**.

Create `local.properties` in the project root:
```properties
sdk.dir=C:/Users/<USER>/AppData/Local/Android/Sdk
```

Build debug APK:
```powershell
gradle assembleDebug --no-daemon
```

Build release AAB (for Google Play):
```powershell
gradle bundleRelease --no-daemon
```

Output paths:
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Release AAB: `app/build/outputs/bundle/release/app-release.aab`

---

## Pre-Release Checklist (Before Uploading to Google Play)

1. **Replace Google AdMob TEST IDs with production IDs:**
   - `app/src/main/AndroidManifest.xml` → `com.google.android.gms.ads.APPLICATION_ID`
   - `app/src/main/java/com/interhost/sizefit/ads/AdConfig.kt` → `BANNER_AD_UNIT_ID`, `INTERSTITIAL_AD_UNIT_ID`, `REWARDED_AD_UNIT_ID`
2. **Configure Release Signing (`signingConfig`):**
   - Generate an upload keystore (`.jks`) — **never commit it to Git**
   - Sign `release` build in `app/build.gradle.kts` (or sign via Android Studio / Play App Signing)
3. **Optional — Connect Google Play Billing (`billing-ktx`):**
   - Wire the **Remove Ads Forever** button in `HomeScreen.kt` to a one-time non-consumable product (e.g. `remove_ads_forever`, \$1.99–\$2.99)
4. **Host Privacy Policy:**
   - Publish `PRIVACY_POLICY.md` (e.g. via GitHub Pages) and paste the HTTPS URL into Google Play Console
5. **Upload Store Assets:**
   - See `PLAY_STORE_LISTING.md` for ready-to-paste EN / RU / KK descriptions, ASO keywords, Data Safety, and Ad declarations
6. **Optional — AdMob Mediation:**
   - Add AppLovin / Unity Ads / Yandex Ads mediation adapters later to boost eCPM
