# Notify AI for Android

Notify AI keeps one Room-backed conversation and exposes it through a persistent Android notification. After one-time setup, respond with the notification's inline **Reply** action; the app UI does not open for normal messages.

## Features

- Minimal persistent notification containing the latest assistant response and an inline Reply action.
- `RemoteInput` receiver starts a short-lived foreground data-sync service for the network request.
- Single persistent conversation in Room. **Reset conversation** clears messages but keeps provider settings and the key.
- OpenRouter first, plus OpenAI, Gemini, and OpenAI-compatible custom endpoints.
- API key encrypted with AES-GCM using a non-exportable Android Keystore key. Android backup is disabled.
- Notification permission prompt and optional battery optimization exemption shortcut for aggressive Android/HyperOS power management.
- Provider errors appear in the notification and offer a Retry action. Requests have connection/read timeouts.

## Build an APK in Android Studio

1. Install Android Studio and its bundled JDK 17.
2. Open this folder (`NotifyAI`) as an existing project. Allow Gradle sync and install Android SDK Platform 35 when prompted.
3. Select **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`.
5. Install it on the phone with Android Studio's Run action or `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

Command-line build (from this folder, with JDK 17 and Android SDK Platform 35 installed):

```powershell
.\gradlew.bat :app:assembleDebug
```

The wrapper downloads Gradle 8.9 on first run. Set `ANDROID_HOME` to the SDK location if Gradle does not find it automatically.

### Build remotely without installing Android Studio

The repository includes a manual GitHub Actions workflow at `.github/workflows/build-apk.yml`. Put this project in a GitHub repository (a private repository is fine), then open **Actions → Build Android APK → Run workflow**. When the run finishes, open it and download the `notify-ai-debug-apk` artifact. The hosted runner installs JDK 17 and Android SDK 35, builds the debug APK, and keeps the artifact for seven days. GitHub Actions usage limits depend on your account and repository visibility.

## First setup

1. Open Notify AI once, choose a provider, enter its model, endpoint (if needed), and API key, then save.
2. Allow notifications. The ongoing conversation notification appears after saving.
3. On Redmi/HyperOS, open the battery settings shortcut and choose **No restrictions** for Notify AI. If the device offers **Autostart**, allow it as well. Labels vary by HyperOS version.
4. Continue the conversation by typing in **Reply** on the notification. This launches a foreground service and returns the answer to the same notification.

### Defaults

| Provider | Default model | Endpoint |
|---|---|---|
| OpenRouter | `openai/gpt-4o-mini` | `https://openrouter.ai/api/v1/chat/completions` |
| OpenAI | `gpt-4o-mini` | `https://api.openai.com/v1/chat/completions` |
| Gemini | `gemini-3.7-flash` | `https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent` |
| OpenAI-compatible | `model-name` | Set the provider's chat completions URL |

The app sends the full conversation with every request. This can increase provider token use over time; reset the conversation manually when desired. Provider API keys and requests are sent directly between the phone and the selected provider.

## Android limits and reliability

- **Force-stop:** Android prevents a force-stopped app from receiving notification actions, broadcasts, and background work until the user manually opens it again. No app can override this platform rule. A normal swipe-away/recents clear is different from force-stop, though some vendor power managers may still stop background work.
- The service only runs while a reply is being processed. Android 15 applies a six-hour daily budget to `dataSync` foreground services; this app uses each run only for a bounded API request and stops immediately afterward.
- Notification permission must remain enabled. If disabled, inline replies cannot be used.
- Battery optimization exemptions are optional and user-controlled. HyperOS may additionally require enabling autostart or locking the app in Recents; exact menus vary by device update.
- Network errors, non-success HTTP responses, malformed/empty responses, and missing keys are shown in the notification. Use **Retry** after fixing the cause. An unsuccessful user message stays in the conversation so retry can reuse it.
- API keys are encrypted at rest, but rooted devices or a compromised OS are outside the protection boundary. Uninstalling the app removes local messages and keys.

## Project details

- Package: `com.example.notifyai`
- Minimum Android: 8.0 (API 26)
- Compile/target SDK: 35 (Android 15)
- Database: Room, `notify-ai.db`
- No server or account service is required.
