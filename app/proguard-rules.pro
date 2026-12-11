# ==============================================================================
# MediSync / BalaJi MediLab — Safe R8 Shrinking Configuration
#
# Uses R8 dead-code & resource shrinking (stripping ~9,900 unused Material icons
# and unused SDK classes) with -dontobfuscate so class/field/method names stay
# intact for Firestore reflection, Room, Koin DI, and Compose stability.
# ==============================================================================

-dontobfuscate
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions

# Keep Kotlin Metadata & Enums
-keep class kotlin.Metadata { *; }
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep ALL App Models (Firestore toObject() reflection + @Exclude annotations)
-keep class com.example.medisync.model.** { *; }

# Keep Room Database, Entities, DAOs, Converters, and generated _Impl classes
-keep class com.example.medisync.data.local.room.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }

# Keep Koin DI & ViewModel constructors
-keep class com.example.medisync.di.** { *; }
-keep class * extends androidx.lifecycle.ViewModel { *; }
-keep class org.koin.** { *; }

# Keep Firebase (Auth, Firestore, FCM, Analytics) & Google Play Integrity
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-keep class com.google.android.play.core.** { *; }
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Keep Cloudinary Android SDK, its JSON parser, and WorkManager reflection
# Note: cloudinary-android:2.5.0 pulls work-runtime:2.7.1 whose bundled ProGuard
# rules omit `{ *; }` on InputMerger, causing R8 full mode to strip
# OverwritingInputMerger.<init>() and fail every UploadJob before doWork() runs.
-keep class com.cloudinary.** { *; }
-keep class org.cloudinary.** { *; }
-keep class com.facebook.imagepipeline.** { *; }
-keep class * extends androidx.work.Worker { *; }
-keep class * extends androidx.work.ListenableWorker { *; }
-keep class * extends androidx.work.InputMerger { *; }
-keep class androidx.work.WorkerParameters { *; }
-keep class * implements androidx.startup.Initializer { *; }
-dontwarn com.cloudinary.**
-dontwarn org.cloudinary.**
-dontwarn com.facebook.**

# Keep Coil & Haze blur
-keep class coil.** { *; }
-keep class dev.chrisbanes.haze.** { *; }

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# OkHttp / Okio optional platform classes
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
