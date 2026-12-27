# Keep AdMob SDK classes
-keep class com.google.android.gms.ads.** { *; }
-dontwarn com.google.android.gms.ads.**

# PDFBox Android's optional legacy JPX codec is intentionally absent.
# SizeFit does not decode JPX images; original page streams remain intact.
-dontwarn com.gemalto.jp2.JP2Decoder
-dontwarn com.gemalto.jp2.JP2Encoder
