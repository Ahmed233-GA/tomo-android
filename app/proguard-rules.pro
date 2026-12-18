# Keep Material Rounded vector icons for 1,763+ dynamic Habit Icon Catalog lookup
-keep class androidx.compose.material.icons.rounded.** { *; }

# Keep Jetpack Glance ActionCallback implementations for release builds
-keep class * implements androidx.glance.appwidget.action.ActionCallback { public <init>(); }
