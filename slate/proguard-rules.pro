# Preserve serializable data classes and Navigation routes under R8 minification
-keep class com.savindu.slate.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
