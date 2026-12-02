# Keep Retrofit & Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses, JavascriptInterface
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,includedescriptorclasses class com.gymapp.data.remote.dto.**$$serializer { *; }
-keepclassmembers class com.gymapp.data.remote.dto.** {
    *** Companion;
}

# Keep WebView @JavascriptInterface callbacks for the Three.js 3D viewer
-keepclassmembers class com.gymapp.feature.intelligence.AnatomyJsBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
