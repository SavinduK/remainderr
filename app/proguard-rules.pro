-keepattributes *Annotation*
-dontwarn kotlinx.serialization.**
-keep class * implements androidx.glance.appwidget.action.ActionCallback { public <init>(); }

