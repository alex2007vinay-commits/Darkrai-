# Darkrai — Private Android Automation Studio

Complete, zero-budget, single-user Android automation APK built with Native Kotlin + Jetpack Compose, minimal light-mode aesthetic, and sequential 6GB RAM-safe video processing.

## Stack
- **UI**: Kotlin + Jetpack Compose (Material 3, Alabaster `#FAFAFA` / White `#FFFFFF` / Crimson `#E11D48`)
- **Build**: AGP `8.13.2`, Gradle `8.13`, Kotlin `2.3.21`, KSP `2.3.6`, `compileSdk = 36`, `targetSdk = 35`, `minSdk = 26`
- **Video**: Jetpack Media3 `1.11.2` (Transformer + GPU Effects + ExoPlayer)
- **Storage & Queue**: Room `2.8.5`, WorkManager `2.12.0` (`dataSync` sequential pipeline), DataStore `1.2.1`
- **Security**: AndroidKeyStore AES-256-GCM encrypted vault, PBKDF2-HMAC-SHA256 PIN lock, Biometric unlock, `allowBackup="false"`, HTTPS-only
- **Free Cloud APIs**: Gemini API (Free Tier), Groq Whisper (`whisper-large-v3-turbo`), Google Drive API v3, YouTube Data API v3, Meta Graph API v22.0, optional Cloudinary unsigned fallback

## Build on Mobile via GitHub Actions (No PC Required)
1. Upload/extract this `Darkrai/` folder into a **private GitHub repository** on the `main` branch.
2. Open the repository on GitHub (Desktop mode in Chrome works cleanly).
3. Go to **Actions** → **Build Darkrai APK** → **Run workflow** (or it triggers automatically on push).
4. Note: This workflow uses `gradle/actions/setup-gradle@v4` with `gradle-version: '8.13'`, so you do **not** need `gradle-wrapper.jar` committed in git.
5. Download the `darkrai-debug-apk` artifact, extract `app-debug.apk`, and install on your Redmi Note 7 / Android phone.

## First-Launch Vault Setup (Optional Free Keys)
- **Gemini API Key**: From Google AI Studio. Defaults to `gemini-2.5-flash` (editable inside Vault if you prefer another model ID).
- **Groq API Key**: From Groq Console for `whisper-large-v3-turbo` timestamped transcripts (25 MB max audio file).
- **Google OAuth 2.0 Client ID (Android / Desktop PKCE)**: Enable Drive API v3 + YouTube Data API v3. Configure redirect URI `darkrai://oauth/callback`.
- **Meta App ID (Optional)**: For Instagram Business Reels (`rupload` or Cloudinary unsigned fallback) + Facebook Page Reels via Meta Graph API v22.0.
- **Manual Account Fallback**: Add up to 6 YouTube, Instagram, or Facebook accounts directly in Vault with access tokens.
- Without API keys configured, Darkrai's **AI Suite & Viral Caretaker** automatically run in clean offline fallback mode.

## Important Version Note
If Maven reports a newer patch version mismatch in CI for any pinned library (such as `2026.06.00` Compose BOM, `media3 1.11.2`, `room 2.8.5`, `work 2.12.0`, or `ksp 2.3.6`), adjust only that version string in `build.gradle.kts` / `app/build.gradle.kts` and re-run the workflow.
