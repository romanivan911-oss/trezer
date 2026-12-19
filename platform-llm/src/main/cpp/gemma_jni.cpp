#include <jni.h>
#include <android/log.h>
#include "whisper.h"
#include <cstdint>
#include <cstring>
#include <fstream>
#include <mutex>
#include <string>
#include <vector>

namespace {
struct EngineContext {
    std::mutex mtx;
    whisper_context* wctx = nullptr;
    std::string model_path;
};
EngineContext& global_ctx() { static EngineContext ctx; return ctx; }
} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_app_aegis_vault_llm_GemmaNativeEngine_nativeLoadModel(JNIEnv* env, jobject, jstring j_path) {
    if (j_path == nullptr) return -1;
    const char* raw = env->GetStringUTFChars(j_path, nullptr);
    if (raw == nullptr) return -1;
    std::string path(raw);
    env->ReleaseStringUTFChars(j_path, raw);

    std::ifstream ifs(path, std::ios::binary | std::ios::ate);
    if (!ifs.is_open()) return -2;
    const std::streamsize size = ifs.tellg();
    if (size < 1024) return -3;

    auto& ctx = global_ctx();
    std::lock_guard<std::mutex> lock(ctx.mtx);
    if (ctx.wctx != nullptr && ctx.model_path == path) return static_cast<jlong>(size);
    if (ctx.wctx != nullptr) { whisper_free(ctx.wctx); ctx.wctx = nullptr; ctx.model_path.clear(); }

    whisper_context_params cparams = whisper_context_default_params();
    cparams.use_gpu = false;
    cparams.flash_attn = false;
    __android_log_print(ANDROID_LOG_INFO, "TrezerWhisper", "Init whisper (%lld bytes)", (long long)size);
    whisper_context* w = whisper_init_from_file_with_params(path.c_str(), cparams);
    if (w == nullptr) { __android_log_print(ANDROID_LOG_ERROR, "TrezerWhisper", "whisper_init failed"); return -5; }
    __android_log_print(ANDROID_LOG_INFO, "TrezerWhisper", "Whisper ready!");
    ctx.wctx = w;
    ctx.model_path = path;
    return static_cast<jlong>(size);
}

extern "C" JNIEXPORT jstring JNICALL
Java_app_aegis_vault_llm_GemmaNativeEngine_nativeTranscribePcm(JNIEnv* env, jobject, jobject direct_pcm_buffer, jint length_bytes, jstring) {
    auto& ctx = global_ctx();
    std::lock_guard<std::mutex> lock(ctx.mtx);
    if (ctx.wctx == nullptr || direct_pcm_buffer == nullptr || length_bytes <= 1) return env->NewStringUTF("");
    auto* pcm_ptr = static_cast<uint8_t*>(env->GetDirectBufferAddress(direct_pcm_buffer));
    const jlong cap = env->GetDirectBufferCapacity(direct_pcm_buffer);
    if (pcm_ptr == nullptr || cap < length_bytes) return env->NewStringUTF("");

    const size_t n_samples = static_cast<size_t>(length_bytes) / 2;
    std::vector<float> pcmf32(n_samples);
    const auto* pcm16 = reinterpret_cast<const int16_t*>(pcm_ptr);
    for (size_t i = 0; i < n_samples; ++i) pcmf32[i] = static_cast<float>(pcm16[i]) / 32768.0f;
    std::memset(pcm_ptr, 0, static_cast<size_t>(length_bytes));

    whisper_full_params wparams = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    wparams.n_threads = 4;
    wparams.greedy.best_of = 1;
    wparams.language = "ru";
    wparams.no_speech_thold = 0.6f;

    wparams.translate = false;
    wparams.no_context = true;
    wparams.single_segment = false;
    wparams.print_progress = false;
    wparams.print_realtime = false;
    wparams.print_timestamps = false;

    std::string out;
    if (whisper_full(ctx.wctx, wparams, pcmf32.data(), static_cast<int>(n_samples)) == 0) {
        const int n_seg = whisper_full_n_segments(ctx.wctx);
        for (int i = 0; i < n_seg; ++i) {
            const char* seg = whisper_full_get_segment_text(ctx.wctx, i);
            if (seg != nullptr) {
                std::string s(seg);
                if (s.find("[BLANK_AUDIO]") == std::string::npos && s.find("[INAUDIBLE]") == std::string::npos) out += s;
            }
        }
    }
    if (!pcmf32.empty()) {
        volatile float* vp = pcmf32.data();
        for (size_t i = 0; i < pcmf32.size(); ++i) vp[i] = 0.0f;
    }
    while (!out.empty() && (out.front() == ' ' || out.front() == '\n')) out.erase(out.begin());
    while (!out.empty() && (out.back() == ' ' || out.back() == '\n')) out.pop_back();
    jstring jres = env->NewStringUTF(out.c_str());
    if (!out.empty()) {
        volatile char* vo = &out[0];
        for (size_t i = 0; i < out.size(); ++i) vo[i] = '\0';
    }
    return jres;
}

extern "C" JNIEXPORT void JNICALL
Java_app_aegis_vault_llm_GemmaNativeEngine_nativeUnloadModel(JNIEnv*, jobject) {
    auto& ctx = global_ctx();
    std::lock_guard<std::mutex> lock(ctx.mtx);
    if (ctx.wctx != nullptr) { whisper_free(ctx.wctx); ctx.wctx = nullptr; }
    ctx.model_path.clear();
}
