# Add project specific ProGuard rules here.
# Keep SpeechRecognizer callback internals (system service binding).
-keep class android.speech.** { *; }
