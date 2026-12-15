# ===== Model Gson: dibaca lewat refleksi, jangan disentuh R8 =====
-keep class com.pterodactyl_app.model.** { *; }
-keepclassmembers class com.pterodactyl_app.model.** { *; }

# ===== Interface Retrofit: dibuat dinamis saat runtime =====
-keep,allowobfuscation,allowshrinking interface com.pterodactyl_app.api.** { *; }
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod, AnnotationDefault

# ===== OkHttp / Okio: banyak class opsional yang tidak ada di perangkat =====
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ===== Kotlin =====
-dontwarn kotlin.**
-keepclassmembers class **$WhenMappings { <fields>; }
-keepclassmembers class **$Companion { *; }

# ===== Enum & keamanan umum =====
-keepclassmembers enum * { *; }
-keep class com.pterodactyl_app.App { *; }
-keep class com.pterodactyl_app.CrashActivity { *; }
