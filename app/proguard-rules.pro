# ------------------------------------------------------------------------------
#+ Authors: 	Ran# <ran.hash@proton.me>
#+ Created: 	2026/12/01 11:18:02.934473
#+ Revised: 	2026/12/08 00:00:29.616285
# ------------------------------------------------------------------------------


# ML Kit's bundled barcode scanner finds its parts by reflection (component
# registrars named in its manifest). AGP 9 runs R8 in full mode, which strips or
# merges them, and BarcodeScanning.getClient() then read a field of a null
# object: the release APK closed the moment the camera opened (0.1.3).
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_barcode_bundled.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_barcode.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common.** { *; }
