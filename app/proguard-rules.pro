# Add project specific ProGuard rules here.
# Keep Moshi-annotated Telegram API DTOs and Retrofit service interfaces intact for release builds.
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep interface com.example.data.TelegramApiService { *; }
