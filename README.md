# PR Finance Manager — Android project

This is an offline-first Android WebView app project. It stores finance data in the app's local WebView storage only. It requests no network permission, has no login/cloud sync, and disables Android app backup.

## Build an APK
1. Install Android Studio (with Android SDK 35) and JDK 17 or newer.
2. Open this folder in Android Studio.
3. Allow Gradle sync to finish.
4. Choose **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
5. Android Studio creates the debug APK under `app/build/outputs/apk/debug/app-debug.apk`.
6. For personal use, transfer that APK to your Android phone and install it. For wider distribution, create a signed release APK from **Build → Generate Signed Bundle / APK**.

## Privacy and limitations
- No INTERNET permission is declared. The app does not connect to banks, brokers, or cloud services.
- Transactions, budgets and settings are stored locally in WebView local storage.
- Export a JSON backup regularly from Reports. Clearing app data or uninstalling can erase records.
- The Finance Helper is a basic offline rule-based helper, not a connected AI service.
- No live market prices, account aggregation, push notifications or biometric authentication are implemented in this starter build.
