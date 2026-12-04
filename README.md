# Bujji Android MVP

Telugu-first voice companion. Tap Speak, ask to call a saved contact or read a message. Confirm calls explicitly. Caregiver setup grants contacts, calling and notification permissions and maps spoken aliases to exact saved contact names.

Reads available SMS and WhatsApp notifications, not full inboxes. Speech recognition and TTS depend on device services and may use network processing. No custom server or paid API. Notification content held in memory. This is a prototype requiring device and accessibility testing.

Build with JDK 17, Android SDK 35 and Gradle 8.9: gradle assembleDebug. GitHub Actions uploads Bujji-APK for installation testing.