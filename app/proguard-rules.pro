# Android WebView invokes these methods by their JavaScript-visible names.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Markwon dispatches visitors by node.getClass(). Each node needs a distinct class.
-keep,allowobfuscation class * extends org.commonmark.node.Node
