# JNI native bridge & models instantiated via FindClass / GetMethodID in yaime_rime_jni.cpp
-keep class info.genzj.yaime.rime.RimeNative { *; }
-keep class info.genzj.yaime.rime.RimeCandidate { *; }
-keep class info.genzj.yaime.rime.RimeContextSnapshot { *; }

# Enums serialized by name in SharedPreferences (ImePreferences)
-keepclassmembers enum info.genzj.yaime.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
