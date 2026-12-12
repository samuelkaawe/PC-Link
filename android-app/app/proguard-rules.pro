# Projeto LAN Link Companion - regras do ProGuard/R8
# Adicione regras de ofuscacao aqui se necessario.

-keep class com.locallink.app.model.** { *; }
-keep class com.locallink.app.network.** { *; }

-dontwarn androidx.**
-dontwarn okhttp3.**
-dontwarn kotlinx.**
