# Future Vision AI Manager

Native Android (Kotlin + Jetpack Compose) educational broadcast manager for generating notices and MCQ quizzes with Gemini, reviewing them in temporary memory, and publishing permanently to Telegram groups.

## Policies Enforced

- **Strict Ephemeral Storage**: Generated notices, MCQs, and polls live only in RAM during preview and admin approval. They are cleared immediately after verified Telegram publishing or rejection. No notice/question history or database is stored.
- **Permanent Telegram Publishing**: Never calls `deleteMessage`, `deleteMessages`, `editMessageText`, or poll expiration timers.
- **Non-Sensitive Group Connection Only**: Selecting a discovered Telegram group (e.g. `FV Class 11th`) saves only its Chat ID and group name via DataStore Preferences.
- **Zero Secret Exposure**: `GEMINI_API_KEY` and `TELEGRAM_BOT_TOKEN` are injected via `.env` / AI Studio Secrets / GitHub Secrets (`BuildConfig`) and redacted from logs and error messages.

## Build APK Automatically on GitHub

1. Push this project to GitHub (any branch).
2. In your GitHub repo, open **Settings → Secrets and variables → Actions → New repository secret** and add:
   - `GEMINI_API_KEY`
   - `TELEGRAM_BOT_TOKEN`
   - `TELEGRAM_CHAT_ID` *(optional default group ID)*
   - *(Optional for Play Store / persistent release signing)*: `UPLOAD_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`
3. Open the **Actions** tab → **Build Android APK** (runs automatically on push, or click **Run workflow**).
4. Once finished, download **future-vision-ai-manager-debug-apk** or **future-vision-ai-manager-release-apk** from the workflow run's **Artifacts** section.

## Build APK Locally

```bash
# Decode debug keystore if not already present
tr -d '[:space:]' < debug.keystore.base64 | base64 -d > debug.keystore

# Run policy unit tests
./gradlew :app:testDebugUnitTest --tests "com.example.PolicyAndWorkflowUnitTest"

# Build Debug APK
./gradlew :app:assembleDebug

# Build Signed Release APK
KEYSTORE_PATH=/path/to/my-upload-key.jks STORE_PASSWORD=... KEY_PASSWORD=... ./gradlew :app:assembleRelease
```
