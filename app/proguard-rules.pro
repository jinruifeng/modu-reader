# ===== 阅读 App 混淆与压缩规则 =====
# 目标：仅压缩体积，不移除运行时依赖的类/成员。

# Kotlin 协程（通过反射/ServiceLoader 加载）
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keep class kotlinx.coroutines.android.AndroidDispatcherFactory { *; }
-dontwarn kotlinx.coroutines.**

# Room（注解生成的实现类、DAO、数据库通过反射实例化）
-keep class androidx.room.** { *; }
-keep class com.ereader.app.data.db.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }

# Jsoup（内部反射）
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**

# Compose runtime（Compose compiler 生成的代码依赖部分反射/注解）
-keep class androidx.compose.** { *; }
-keep class androidx.lifecycle.** { *; }
-dontwarn androidx.compose.**

# Application / Activity 必须保留（清单引用）
-keep class com.ereader.app.EReaderApp { *; }
-keep class com.ereader.app.MainActivity { *; }

# DataStore / 序列化数据类
-keep class com.ereader.app.data.model.** { *; }
# 解析缓存用 Java Serializable 落盘：保留 Serializable 实现与全部字段，避免 R8 破坏反序列化
-keep class com.ereader.app.parser.ParseCache$Entry { *; }
-keep class com.ereader.app.data.model.ParsedBook { *; }
-keep class com.ereader.app.data.model.Chapter { *; }
-keep class com.ereader.app.data.model.StyledSpan { *; }
-keep class com.ereader.app.data.model.BookFormat { *; }
-keep class com.ereader.app.data.model.ChapterKind { *; }

# 保留注解与签名（Kotlin 元数据、Room/Compose 注解）
-keepattributes *Annotation*
-keepattributes Signature
-keepattributes InnerClasses
-keepattributes EnclosingMethod
-keepattributes RuntimeVisibleAnnotations

# 通用：保留枚举
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
