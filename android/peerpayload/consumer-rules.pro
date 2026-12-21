# kotlinx.serialization: keep generated serializers of PeerPayload's @Serializable classes.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.peerpayload.connect.** {
    *** Companion;
}
-keepclasseswithmembers class com.peerpayload.connect.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.peerpayload.connect.**$$serializer { *; }
# BouncyCastle lightweight API is used directly (no JCA provider lookup by name),
# but its ASN.1 classes are reached reflectively in a few places.
-keep class org.bouncycastle.asn1.** { *; }
-dontwarn org.bouncycastle.**
