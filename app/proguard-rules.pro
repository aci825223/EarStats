# Keep LSPosed / Xposed entry points & hooks intact
-keep class com.earstats.app.xposed.** { *; }
-dontwarn de.robv.android.xposed.**

# Keep ContentProvider, Services, BroadcastReceivers, and Activity
-keep class com.earstats.app.provider.EarStatsProvider { *; }
-keep class com.earstats.app.tracking.** { *; }
-keep class com.earstats.app.EarStatsApp { *; }
-keep class com.earstats.app.MainActivity { *; }

# Keep Kyant0 Liquid Glass Backdrop & Shapes shader/node classes intact
-keep class com.kyant.backdrop.** { *; }
-keep class com.kyant.shapes.** { *; }

# Keep data models, features & diagnostics used across state/serialization/reporting
-keep class com.earstats.app.data.ModelsKt { *; }
-keep class com.earstats.app.data.** { *; }
-keep class com.earstats.app.features.** { *; }
-keep class com.earstats.app.diagnostics.** { *; }
-keep class androidx.core.content.FileProvider { *; }
