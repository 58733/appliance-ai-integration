# kotlinx.serialization 在 R8 下需要保留序列化器的反射查找
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

# MCP DTO 通过 kotlinx.serialization 反序列化，保留其 companion 与 serializer
-keep class com.appliance.integration.mcp.** { *; }
-keep class kotlinx.serialization.json.Json { *; }

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
