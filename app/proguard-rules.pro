# Keep Jetpack Glance ActionCallback implementations for release builds
-keep class * implements androidx.glance.appwidget.action.ActionCallback { public <init>(); }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { public <init>(); }

# Keep kotlinx.serialization generated serializers and @Serializable backup models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.tomo.habits.core.data.**$$serializer { *; }
-keepclassmembers class com.tomo.habits.core.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.tomo.habits.core.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room database implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**
