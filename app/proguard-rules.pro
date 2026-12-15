-keepattributes *Annotation*

-keepclassmembers class dev.qualbyy.drdlauncher.widget.DrdJsBridge {
    @android.webkit.JavascriptInterface <methods>;
}

-keep enum dev.qualbyy.drdlauncher.data.** { *; }
