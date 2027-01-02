# Ancla (MindfulnessLocal) R8 / ProGuard Rules

# Keep Application & WorkManager host entrypoints
-keep class bo.com.fdx.mindfulnesslocal.AnclaApplication { *; }
-keep class bo.com.fdx.mindfulnesslocal.feature.habits.AnclaReminderWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class bo.com.fdx.mindfulnesslocal.sync.AnclaSyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class bo.com.fdx.mindfulnesslocal.**$$serializer { *; }
-keepclassmembers class bo.com.fdx.mindfulnesslocal.** {
    *** Companion;
}
-keepclasseswithmembers class bo.com.fdx.mindfulnesslocal.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room Database entities and DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# OkHttp / Okio optional runtime platform warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn kotlin.annotations.jvm.**
