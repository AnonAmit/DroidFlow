#include "llama.h"
#include <jni.h>
#include <atomic>
#include <algorithm>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

namespace {
std::mutex gate;
std::once_flag init;
std::atomic<jlong> cancelled{0};
using Model = std::unique_ptr<llama_model, decltype(&llama_model_free)>;
Model loaded(nullptr, llama_model_free);
bool abort_decode(void* data) {
    return cancelled.load() >= *static_cast<jlong*>(data);
}
void quiet(enum ggml_log_level, const char*, void*) {}
}

extern "C" JNIEXPORT void JNICALL
Java_dev_droidflow_Native_cancel(JNIEnv*, jobject, jlong id) {
    auto prev = cancelled.load();
    while (prev < id && !cancelled.compare_exchange_weak(prev, id)) {}
}

extern "C" JNIEXPORT void JNICALL
Java_dev_droidflow_Native_unload(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> guard(gate);
    loaded.reset();
}

// Single model per session. All strings except the private filename travel as UTF-8 bytes.
extern "C" JNIEXPORT jint JNICALL
Java_dev_droidflow_Native_generate(JNIEnv* env, jobject, jlong id, jstring file,
                                  jbyteArray prompt, jint threads, jint context, jobject sink) {
    std::lock_guard<std::mutex> guard(gate);
    try {
        if (abort_decode(&id)) return -1;
        std::call_once(init, [] { llama_log_set(quiet, nullptr); llama_backend_init(); });
        if (!loaded) {
            auto params = llama_model_default_params();
            params.n_gpu_layers = 0;
            params.progress_callback = [](float, void* data) { return !abort_decode(data); };
            params.progress_callback_user_data = &id;
            const auto path = env->GetStringUTFChars(file, nullptr);
            if (!path) return -2;
            std::string filename(path);
            env->ReleaseStringUTFChars(file, path);
            loaded.reset(llama_model_load_from_file(filename.c_str(), params));
        }
        if (!loaded || abort_decode(&id)) return -2;
        const auto tpl = llama_model_chat_template(loaded.get(), nullptr);
        if (!tpl) return -3;
        std::string raw(env->GetArrayLength(prompt), '\0');
        env->GetByteArrayRegion(prompt, 0, raw.size(), reinterpret_cast<jbyte*>(raw.data()));
        llama_chat_message msg{"user", raw.c_str()};
        std::vector<char> formatted(raw.size() * 2 + 2048);
        int len = llama_chat_apply_template(tpl, &msg, 1, true, formatted.data(), formatted.size());
        if (len <= 0 || len >= (int)formatted.size()) return -3;
        const auto vocab = llama_model_get_vocab(loaded.get());
        auto config = llama_context_default_params();
        config.n_ctx = std::clamp<int>(context, 1024, 4096);
        config.n_batch = 256;
        config.n_threads = config.n_threads_batch = std::clamp<int>(threads, 1, 6);
        std::vector<llama_token> tokens(config.n_ctx);
        int count = llama_tokenize(vocab, formatted.data(), len, tokens.data(), tokens.size(), true, true);
        if (count <= 0 || count + 128 > (int)tokens.size()) return -4;
        std::unique_ptr<llama_context, decltype(&llama_free)> ctx(
            llama_init_from_model(loaded.get(), config), llama_free);
        if (!ctx) return -5;
        llama_set_abort_callback(ctx.get(), abort_decode, &id);
        for (int i=0; i<count; i+=256) {
            if (abort_decode(&id)) return -1;
            if (llama_decode(ctx.get(), llama_batch_get_one(tokens.data()+i, std::min(256,count-i)))) return -6;
        }
        std::unique_ptr<llama_sampler, decltype(&llama_sampler_free)> sampler(
            llama_sampler_init_greedy(), llama_sampler_free);
        auto receive = env->GetMethodID(env->GetObjectClass(sink), "receive", "([B)V");
        if (!receive || !sampler) return -7;
        for (int i=0; i<128; i++) {
            if (abort_decode(&id)) return -1;
            auto token = llama_sampler_sample(sampler.get(), ctx.get(), -1);
            if (llama_vocab_is_eog(vocab, token)) return i;
            char piece[4096];
            auto size = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, false);
            if (size < 0) return -8;
            auto bytes = env->NewByteArray(size);
            if (!bytes) return -8;
            env->SetByteArrayRegion(bytes, 0, size, reinterpret_cast<jbyte*>(piece));
            env->CallVoidMethod(sink, receive, bytes);
            env->DeleteLocalRef(bytes);
            if (env->ExceptionCheck()) return -8;
            if (llama_decode(ctx.get(), llama_batch_get_one(&token, 1))) return -6;
        }
        return 128;
    } catch (...) { return -9; }
}
// END_OF_BRIDGE
