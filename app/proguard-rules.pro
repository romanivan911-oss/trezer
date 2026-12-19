# 1. Сохранение BouncyCastle (Argon2id использует рефлексивную загрузку алгоритмов/провайдеров)
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

# 2. Сохранение точек входа Activity / Service (включая изолированный процесс :llm)
-keep class app.aegis.vault.MainActivity { *; }
-keep class app.aegis.vault.llm.GemmaService { *; }

# 3. Сохранение Compose runtime / Saver / Parcelable точек входа
-keepclassmembers class * implements androidx.compose.runtime.saveable.Saver {
    *;
}
-keepclassmembers class * {
    @androidx.compose.runtime.Composable <methods>;
}
-dontwarn androidx.compose.**

-keep class com.google.ai.edge.litertlm.** { *; }
-keepclassmembers class com.google.ai.edge.litertlm.** { *; }
-keep class com.google.gson.** { *; }
-dontwarn com.google.ai.edge.litertlm.**
