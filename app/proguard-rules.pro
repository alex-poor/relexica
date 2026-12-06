# Relexica R8/ProGuard rules.
# Compose, Room, kotlinx-serialization/parcelize and AndroidX ship their own
# consumer rules; these cover the app's own reflective/edge cases.

# Language subclasses are instantiated from Language.allLanguages and must survive.
-keep class com.serwylo.lexica.lang.** { *; }

# Parcelable CREATORs (kotlin-parcelize GameMode etc.).
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# Third-party libs without bundled rules.
-dontwarn com.google.zxing.**
-dontwarn io.github.tonnyl.whatsnew.**
