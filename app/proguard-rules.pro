# Keep Firestore POJOs & data models intact for reflection-based deserialization (toObject/toObjects)
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
-keep class com.example.data.model.** { *; }
-keep class com.example.data.sheets.SheetTransactionRow { *; }
-keep class com.example.data.sheets.BotWaCommandRow { *; }

# Keep BuildConfig and Credential Manager / Google Identity reflection classes
-keep class com.example.BuildConfig { *; }
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Firebase AI Logic / AppCheck / Firestore
-keepclassmembers class * {
    @com.google.firebase.firestore.* <fields>;
    @com.google.firebase.firestore.* <methods>;
}

# Suppress harmless warnings for optional OkHttp / Conscrypt desktop/conscrypt refs
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
