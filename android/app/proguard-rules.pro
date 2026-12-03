-keepattributes *Annotation*, InnerClasses
-keepclassmembers class id.tugasku.data.backup.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
