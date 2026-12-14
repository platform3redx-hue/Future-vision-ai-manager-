# Future Vision AI Manager

Native Android (Kotlin + Jetpack Compose) educational broadcast manager for generating notices and MCQ quizzes with Gemini, reviewing them in temporary memory, and publishing permanently to Telegram groups.

## Policies Enforced

- **Strict Ephemeral Storage**: Generated notices, MCQs, and polls live only in RAM during preview and admin approval. They are cleared immediately after verified Telegram publishing or rejection. No notice/question history or database is stored.
- **Permanent Telegram Publishing**: Never calls `deleteMessage`, `deleteMessages`, `editMessageText`, or poll expiration timers.
- **Non-Sensitive Group Connection Only**: Selecting a discovered Telegram group (e.g. `FV Class 11th`) saves only its Chat ID and group name via DataStore Preferences.
- **Zero Secret Exposure**: `GEMINI_API_KEY` and `TELEGRAM_BOT_TOKEN` are injected via `.env` / AI Studio Secrets (`BuildConfig`) and redacted from logs and error messages.

## Configuration

Copy `.env.example` to `.env` (never commit `.env`) or configure these in **AI Studio Secrets** / **GitHub Repository Secrets**:

```properties
GEMINI_API_KEY=your_gemini_api_key
TELEGRAM_BOT_TOKEN=your_telegram_bot_token
TELEGRAM_CHAT_ID=your_default_chat_id
```

## Build APK Locally

```bash
# Decode debug keystore if not already present
base64 -d debug.keystore.base64 > debug.keystore

# Run policy unit tests
./gradlew :app:testDebugUnitTest --tests "com.example.PolicyAndWorkflowUnitTest"

# Build Debug APK
./gradlew :app:assembleDebug

# Build Signed Release APK (requires upload keystore)
KEYSTORE_PATH=/path/to/my-upload-key.jks STORE_PASSWORD=... KEY_PASSWORD=... ./gradlew :app:assembleRelease
```
