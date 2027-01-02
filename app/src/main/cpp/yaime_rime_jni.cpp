#include <android/log.h>
#include <jni.h>
#include <rime_api.h>

#include <atomic>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

namespace {

constexpr const char* kLogTag = "YaIME-RimeJNI";

std::mutex g_lifecycle_mutex;
bool g_setup_done = false;
bool g_initialized = false;
std::string g_shared_dir;
std::string g_user_dir;
std::string g_log_dir;

void RimeNotifyCallback(void* /*context_object*/,
                        RimeSessionId session_id,
                        const char* message_type,
                        const char* message_value) {
    __android_log_print(
        ANDROID_LOG_INFO,
        kLogTag,
        "Rime notify [sid=%lu] %s: %s",
        static_cast<unsigned long>(session_id),
        message_type ? message_type : "",
        message_value ? message_value : ""
    );
}

std::string JStringToStdString(JNIEnv* env, jstring jstr) {
    if (!jstr) return "";
    const char* chars = env->GetStringUTFChars(jstr, nullptr);
    if (!chars) return "";
    std::string out(chars);
    env->ReleaseStringUTFChars(jstr, chars);
    return out;
}

jstring StdStringToJString(JNIEnv* env, const char* cstr) {
    if (!cstr) return env->NewStringUTF("");
    return env->NewStringUTF(cstr);
}

#ifndef YAIME_DISTRIBUTION_VERSION
#define YAIME_DISTRIBUTION_VERSION "unknown"
#endif

RimeTraits MakeTraits() {
    RIME_STRUCT(RimeTraits, traits);
    traits.shared_data_dir = g_shared_dir.c_str();
    traits.user_data_dir = g_user_dir.c_str();
    traits.distribution_name = "YaIME";
    traits.distribution_code_name = "yaime";
    traits.distribution_version = YAIME_DISTRIBUTION_VERSION;
    traits.app_name = "rime.yaime";
    traits.min_log_level = 1; // WARNING+
    traits.log_dir = g_log_dir.c_str();
    return traits;
}

} // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_info_genzj_yaime_rime_RimeNative_nativeStartup(
    JNIEnv* env,
    jobject /*thiz*/,
    jstring sharedDataDir,
    jstring userDataDir,
    jstring logDir,
    jboolean fullCheck
) {
    std::lock_guard<std::mutex> lock(g_lifecycle_mutex);
    RimeApi* api = rime_get_api();
    if (!api) {
        __android_log_print(ANDROID_LOG_ERROR, kLogTag, "rime_get_api() returned null");
        return JNI_FALSE;
    }

    g_shared_dir = JStringToStdString(env, sharedDataDir);
    g_user_dir = JStringToStdString(env, userDataDir);
    g_log_dir = JStringToStdString(env, logDir);

    RimeTraits traits = MakeTraits();
    if (!g_setup_done) {
        api->setup(&traits);
        api->set_notification_handler(RimeNotifyCallback, nullptr);
        g_setup_done = true;
    }

    if (g_initialized) {
        api->finalize();
        g_initialized = false;
    }

    api->initialize(&traits);
    g_initialized = true;

    if (api->start_maintenance(fullCheck ? True : False)) {
        api->join_maintenance_thread();
    }
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_info_genzj_yaime_rime_RimeNative_nativeDeploy(
    JNIEnv* env,
    jobject /*thiz*/,
    jstring sharedDataDir,
    jstring userDataDir,
    jstring logDir
) {
    std::lock_guard<std::mutex> lock(g_lifecycle_mutex);
    RimeApi* api = rime_get_api();
    if (!api) return JNI_FALSE;

    g_shared_dir = JStringToStdString(env, sharedDataDir);
    g_user_dir = JStringToStdString(env, userDataDir);
    g_log_dir = JStringToStdString(env, logDir);

    if (g_initialized) {
        api->finalize();
        g_initialized = false;
    }

    RimeTraits traits = MakeTraits();
    if (!g_setup_done) {
        api->setup(&traits);
        api->set_notification_handler(RimeNotifyCallback, nullptr);
        g_setup_done = true;
    }

    api->initialize(&traits);
    g_initialized = true;

    if (api->start_maintenance(True)) {
        api->join_maintenance_thread();
    }
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_info_genzj_yaime_rime_RimeNative_nativeShutdown(
    JNIEnv* /*env*/,
    jobject /*thiz*/
) {
    std::lock_guard<std::mutex> lock(g_lifecycle_mutex);
    RimeApi* api = rime_get_api();
    if (api && g_initialized) {
        api->finalize();
        g_initialized = false;
    }
}

JNIEXPORT jlong JNICALL
Java_info_genzj_yaime_rime_RimeNative_nativeCreateSession(
    JNIEnv* /*env*/,
    jobject /*thiz*/
) {
    RimeApi* api = rime_get_api();
    if (!api || !g_initialized) return 0L;
    return static_cast<jlong>(api->create_session());
}

JNIEXPORT void JNICALL
Java_info_genzj_yaime_rime_RimeNative_nativeDestroySession(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong sessionId
) {
    RimeApi* api = rime_get_api();
    if (api && g_initialized && sessionId != 0L) {
        api->destroy_session(static_cast<RimeSessionId>(sessionId));
    }
}

JNIEXPORT jboolean JNICALL
Java_info_genzj_yaime_rime_RimeNative_nativeSelectSchema(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong sessionId,
    jstring schemaId
) {
    RimeApi* api = rime_get_api();
    if (!api || !g_initialized || sessionId == 0L) return JNI_FALSE;
    std::string id = JStringToStdString(env, schemaId);
    return api->select_schema(static_cast<RimeSessionId>(sessionId), id.c_str())
               ? JNI_TRUE
               : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_info_genzj_yaime_rime_RimeNative_nativeProcessKey(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong sessionId,
    jint keyCode,
    jint mask
) {
    RimeApi* api = rime_get_api();
    if (!api || !g_initialized || sessionId == 0L) return JNI_FALSE;
    return api->process_key(static_cast<RimeSessionId>(sessionId), keyCode, mask)
               ? JNI_TRUE
               : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_info_genzj_yaime_rime_RimeNative_nativeCommitComposition(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong sessionId
) {
    RimeApi* api = rime_get_api();
    if (!api || !g_initialized || sessionId == 0L) return JNI_FALSE;
    return api->commit_composition(static_cast<RimeSessionId>(sessionId))
               ? JNI_TRUE
               : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_info_genzj_yaime_rime_RimeNative_nativeClearComposition(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong sessionId
) {
    RimeApi* api = rime_get_api();
    if (api && g_initialized && sessionId != 0L) {
        api->clear_composition(static_cast<RimeSessionId>(sessionId));
    }
}

JNIEXPORT jstring JNICALL
Java_info_genzj_yaime_rime_RimeNative_nativeGetCommitText(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong sessionId
) {
    RimeApi* api = rime_get_api();
    if (!api || !g_initialized || sessionId == 0L) return nullptr;

    RIME_STRUCT(RimeCommit, commit);
    if (!api->get_commit(static_cast<RimeSessionId>(sessionId), &commit)) {
        return nullptr;
    }
    jstring result = commit.text ? env->NewStringUTF(commit.text) : nullptr;
    api->free_commit(&commit);
    return result;
}

JNIEXPORT jboolean JNICALL
Java_info_genzj_yaime_rime_RimeNative_nativeSelectCandidate(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong sessionId,
    jint index
) {
    RimeApi* api = rime_get_api();
    if (!api || !g_initialized || sessionId == 0L || index < 0) return JNI_FALSE;
    return api->select_candidate(static_cast<RimeSessionId>(sessionId), static_cast<size_t>(index))
               ? JNI_TRUE
               : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_info_genzj_yaime_rime_RimeNative_nativeHighlightCandidate(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong sessionId,
    jint index
) {
    RimeApi* api = rime_get_api();
    if (!api || !g_initialized || sessionId == 0L || index < 0) return JNI_FALSE;
    if (!RIME_API_AVAILABLE(api, highlight_candidate)) return JNI_FALSE;
    return api->highlight_candidate(
               static_cast<RimeSessionId>(sessionId),
               static_cast<size_t>(index)
           )
               ? JNI_TRUE
               : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_info_genzj_yaime_rime_RimeNative_nativeDeleteCandidate(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong sessionId,
    jint index
) {
    RimeApi* api = rime_get_api();
    if (!api || !g_initialized || sessionId == 0L || index < 0) return JNI_FALSE;
    if (!RIME_API_AVAILABLE(api, delete_candidate)) return JNI_FALSE;
    return api->delete_candidate(
               static_cast<RimeSessionId>(sessionId),
               static_cast<size_t>(index)
           )
               ? JNI_TRUE
               : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_info_genzj_yaime_rime_RimeNative_nativeSetOption(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong sessionId,
    jstring option,
    jboolean value
) {
    RimeApi* api = rime_get_api();
    if (!api || !g_initialized || sessionId == 0L) return;
    std::string opt = JStringToStdString(env, option);
    api->set_option(static_cast<RimeSessionId>(sessionId), opt.c_str(), value ? True : False);
}

JNIEXPORT jboolean JNICALL
Java_info_genzj_yaime_rime_RimeNative_nativeGetOption(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong sessionId,
    jstring option
) {
    RimeApi* api = rime_get_api();
    if (!api || !g_initialized || sessionId == 0L) return JNI_FALSE;
    std::string opt = JStringToStdString(env, option);
    return api->get_option(static_cast<RimeSessionId>(sessionId), opt.c_str())
               ? JNI_TRUE
               : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_info_genzj_yaime_rime_RimeNative_nativeGetVersion(
    JNIEnv* env,
    jobject /*thiz*/
) {
    RimeApi* api = rime_get_api();
    if (!api || !RIME_API_AVAILABLE(api, get_version)) {
        return env->NewStringUTF("unknown");
    }
    return StdStringToJString(env, api->get_version());
}

JNIEXPORT jobject JNICALL
Java_info_genzj_yaime_rime_RimeNative_nativeGetContext(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong sessionId,
    jint maxCandidates
) {
    jclass snapshotClass = env->FindClass("info/genzj/yaime/rime/RimeContextSnapshot");
    jclass candClass = env->FindClass("info/genzj/yaime/rime/RimeCandidate");
    if (!snapshotClass || !candClass) return nullptr;

    jmethodID candCtor = env->GetMethodID(
        candClass, "<init>", "(Ljava/lang/String;Ljava/lang/String;)V"
    );
    jmethodID snapshotCtor = env->GetMethodID(
        snapshotClass,
        "<init>",
        "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;I[Linfo/genzj/yaime/rime/RimeCandidate;Z)V"
    );
    if (!candCtor || !snapshotCtor) return nullptr;

    RimeApi* api = rime_get_api();
    if (!api || !g_initialized || sessionId == 0L) {
        jobjectArray emptyArr = env->NewObjectArray(0, candClass, nullptr);
        jstring empty = env->NewStringUTF("");
        return env->NewObject(snapshotClass, snapshotCtor, empty, empty, empty, 0, emptyArr, JNI_FALSE);
    }

    auto sid = static_cast<RimeSessionId>(sessionId);
    RIME_STRUCT(RimeContext, ctx);
    if (!api->get_context(sid, &ctx)) {
        jobjectArray emptyArr = env->NewObjectArray(0, candClass, nullptr);
        jstring empty = env->NewStringUTF("");
        return env->NewObject(snapshotClass, snapshotCtor, empty, empty, empty, 0, emptyArr, JNI_FALSE);
    }

    const char* rawInputC = api->get_input ? api->get_input(sid) : nullptr;
    std::string rawInput = rawInputC ? rawInputC : "";
    std::string preedit = ctx.composition.preedit ? ctx.composition.preedit : "";
    std::string commitPreview = ctx.commit_text_preview ? ctx.commit_text_preview : "";
    int highlightedIndex = ctx.menu.page_no * ctx.menu.page_size + ctx.menu.highlighted_candidate_index;
    if (highlightedIndex < 0) highlightedIndex = 0;

    int limit = maxCandidates > 0 ? maxCandidates : 60;
    std::vector<std::pair<std::string, std::string>> cands;
    cands.reserve(static_cast<size_t>(limit));
    bool hasMore = false;

    RimeCandidateListIterator it = {};
    if (api->candidate_list_begin && api->candidate_list_begin(sid, &it)) {
        while (api->candidate_list_next(&it)) {
            if (static_cast<int>(cands.size()) >= limit) {
                hasMore = true;
                break;
            }
            std::string text = it.candidate.text ? it.candidate.text : "";
            std::string comment = it.candidate.comment ? it.candidate.comment : "";
            cands.emplace_back(std::move(text), std::move(comment));
        }
        api->candidate_list_end(&it);
    }

    api->free_context(&ctx);

    jobjectArray candArray = env->NewObjectArray(static_cast<jsize>(cands.size()), candClass, nullptr);
    for (size_t i = 0; i < cands.size(); ++i) {
        jstring jText = env->NewStringUTF(cands[i].first.c_str());
        jstring jComment = env->NewStringUTF(cands[i].second.c_str());
        jobject candObj = env->NewObject(candClass, candCtor, jText, jComment);
        env->SetObjectArrayElement(candArray, static_cast<jsize>(i), candObj);
        env->DeleteLocalRef(jText);
        env->DeleteLocalRef(jComment);
        env->DeleteLocalRef(candObj);
    }

    jstring jRaw = env->NewStringUTF(rawInput.c_str());
    jstring jPreedit = env->NewStringUTF(preedit.c_str());
    jstring jPreview = env->NewStringUTF(commitPreview.c_str());
    jobject snapshot = env->NewObject(
        snapshotClass,
        snapshotCtor,
        jRaw,
        jPreedit,
        jPreview,
        highlightedIndex,
        candArray,
        hasMore ? JNI_TRUE : JNI_FALSE
    );
    env->DeleteLocalRef(jRaw);
    env->DeleteLocalRef(jPreedit);
    env->DeleteLocalRef(jPreview);
    env->DeleteLocalRef(candArray);
    return snapshot;
}

} // extern "C"
