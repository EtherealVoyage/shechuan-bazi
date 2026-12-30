# 涉川八字 R8 最小化保留规则（不整包粗暴 keep）

# kotlinx.serialization 仅定向兜底保留本应用 data 包中 3 个 @Serializable DTO 的序列化入口：
# 配合库自带 kotlinx-serialization-common.pro / -r8.pro；DTO 字段本身允许混淆（allowobfuscation），
# JSON 键名由编译期写入 $$serializer 的 descriptor 常量保证，不依赖混淆后的 JVM 字段名。
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault,Signature,InnerClasses,EnclosingMethod

-keep,allowobfuscation,includedescriptorclasses class io.github.etherealvoyage.bazi.data.SettingsDto {
    <fields>;
}
-keep,allowobfuscation,includedescriptorclasses class io.github.etherealvoyage.bazi.data.ProfileDto {
    <fields>;
}
-keep,allowobfuscation,includedescriptorclasses class io.github.etherealvoyage.bazi.data.ProfilesFileDto {
    <fields>;
}

-keepclasseswithmembers class io.github.etherealvoyage.bazi.data.SettingsDto {
    static ** Companion;
}
-keepclasseswithmembers class io.github.etherealvoyage.bazi.data.ProfileDto {
    static ** Companion;
}
-keepclasseswithmembers class io.github.etherealvoyage.bazi.data.ProfilesFileDto {
    static ** Companion;
}

-keepclassmembers class io.github.etherealvoyage.bazi.data.SettingsDto$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class io.github.etherealvoyage.bazi.data.ProfileDto$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class io.github.etherealvoyage.bazi.data.ProfilesFileDto$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class io.github.etherealvoyage.bazi.data.SettingsDto$$serializer { *; }
-keep,includedescriptorclasses class io.github.etherealvoyage.bazi.data.ProfileDto$$serializer { *; }
-keep,includedescriptorclasses class io.github.etherealvoyage.bazi.data.ProfilesFileDto$$serializer { *; }
