#include <jni.h>
#include <android/log.h>
#include <cstdint>
#include <array>
#include "stable-diffusion.h"

#define LOG_TAG "AICreativeJ"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

struct ProgressBridge {
    JNIEnv* env;
    jobject listener;
    jmethodID method;
};

static void on_diffusion_progress(int step, int steps, float, void* user_data) {
    auto* bridge = static_cast<ProgressBridge*>(user_data);
    if (bridge == nullptr || bridge->env == nullptr || bridge->listener == nullptr || bridge->method == nullptr) return;
    bridge->env->CallVoidMethod(bridge->listener, bridge->method, static_cast<jint>(step), static_cast<jint>(steps));
    if (bridge->env->ExceptionCheck()) {
        bridge->env->ExceptionDescribe();
        bridge->env->ExceptionClear();
    }
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_capcero_android_NativeDiffusionGenerator_nativeCreateContext(
    JNIEnv* env, jobject, jstring jModelPath, jint cpuThreads) {
    const char* modelPath = env->GetStringUTFChars(jModelPath, nullptr);
    if (modelPath == nullptr) return 0;
    sd_ctx_params_t params;
    sd_ctx_params_init(&params);
    params.model_path = modelPath;
    params.n_threads = cpuThreads > 0 ? cpuThreads : 0;
    sd_ctx_t* ctx = new_sd_ctx(&params);
    env->ReleaseStringUTFChars(jModelPath, modelPath);
    if (ctx == nullptr) {
        LOGE("Could not load Stable Diffusion model context");
        return 0;
    }
    return reinterpret_cast<jlong>(ctx);
}

extern "C" JNIEXPORT jintArray JNICALL
Java_com_capcero_android_NativeDiffusionGenerator_nativeGenerateImage(
    JNIEnv* env, jobject, jlong contextHandle, jstring jPrompt,
    jint steps, jfloat cfgScale, jint sampleMethod, jlong seed, jint width, jint height, jobject progressListener) {
    auto* ctx = reinterpret_cast<sd_ctx_t*>(contextHandle);
    if (ctx == nullptr) return nullptr;
    // Reject invalid or unexpectedly large dimensions before any pixel-count
    // multiplication or Java-array allocation.
    if (width <= 0 || height <= 0 || width > 640 || height > 960 ||
        !((width == 384 && height == 576) ||
          (width == 512 && height == 768) ||
          (width == 640 && height == 960))) {
        LOGE("Rejected unsupported image dimensions: %d x %d", width, height);
        return nullptr;
    }

    const char* prompt = env->GetStringUTFChars(jPrompt, nullptr);
    if (prompt == nullptr) return nullptr;

    sd_img_gen_params_t params;
    sd_img_gen_params_init(&params);
    params.prompt = prompt;
    params.negative_prompt = "text, watermark, subtitles, logo, low quality, blurry";
    params.width = width;
    params.height = height;
    params.seed = static_cast<int64_t>(seed);
    params.batch_count = 1;
    params.sample_params.sample_steps = steps;
    params.sample_params.guidance.txt_cfg = cfgScale;
    // SD-Turbo uses Euler ancestral; DreamShaper LCM requires the LCM sampler
    // and LCM scheduler. The standard SD 1.5 path retains its Euler ancestral setup.
    if (sampleMethod == 9) {
        params.sample_params.sample_method = LCM_SAMPLE_METHOD;
        params.sample_params.scheduler = LCM_SCHEDULER;
    } else {
        params.sample_params.sample_method = EULER_A_SAMPLE_METHOD;
        params.sample_params.scheduler = DISCRETE_SCHEDULER;
    }

    jobject globalListener = nullptr;
    ProgressBridge bridge{env, nullptr, nullptr};
    if (progressListener != nullptr) {
        globalListener = env->NewGlobalRef(progressListener);
        bridge.listener = globalListener;
        jclass listenerClass = env->GetObjectClass(progressListener);
        bridge.method = env->GetMethodID(listenerClass, "onProgress", "(II)V");
        env->DeleteLocalRef(listenerClass);
    }

    sd_set_progress_callback(on_diffusion_progress, progressListener != nullptr ? &bridge : nullptr);
    sd_image_t* images = nullptr;
    int count = 0;
    const bool ok = generate_image(ctx, &params, &images, &count);
    sd_set_progress_callback(nullptr, nullptr);

    if (globalListener != nullptr) env->DeleteGlobalRef(globalListener);
    env->ReleaseStringUTFChars(jPrompt, prompt);

    if (!ok || images == nullptr || count < 1) {
        LOGE("Image generation failed");
        if (images) free_sd_images(images, count);
        return nullptr;
    }

    const sd_image_t& image = images[0];
    if (image.data == nullptr || image.width != static_cast<uint32_t>(width) ||
        image.height != static_cast<uint32_t>(height) ||
        image.channel < 1 || image.channel > 4) {
        LOGE("Native engine returned invalid image dimensions or channels");
        free_sd_images(images, count);
        return nullptr;
    }

    const int pixelCount = width * height;
    jintArray result = env->NewIntArray(pixelCount);
    if (result != nullptr) {
        // Convert in small chunks instead of allocating a second full-frame native
        // pixel buffer alongside the Java int[] and the final Android Bitmap.
        constexpr int kChunkPixels = 16 * 1024;
        // Fixed-size stack storage avoids a heap allocation (and possible
        // std::bad_alloc) while keeping the temporary conversion buffer small.
        std::array<jint, kChunkPixels> pixels{};
        for (int offset = 0; offset < pixelCount; offset += kChunkPixels) {
            const int chunkSize = (pixelCount - offset < kChunkPixels)
                ? pixelCount - offset : kChunkPixels;
            for (int local = 0; local < chunkSize; ++local) {
                const int sourceIndex = (offset + local) * image.channel;
                const uint8_t r = image.data[sourceIndex];
                const uint8_t g = image.channel > 1 ? image.data[sourceIndex + 1] : r;
                const uint8_t b = image.channel > 2 ? image.data[sourceIndex + 2] : r;
                pixels[static_cast<size_t>(local)] =
                    static_cast<jint>(0xFF000000u | (r << 16) | (g << 8) | b);
            }
            env->SetIntArrayRegion(result, offset, chunkSize, pixels.data());
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
                env->DeleteLocalRef(result);
                result = nullptr;
                break;
            }
        }
    }
    free_sd_images(images, count);
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_capcero_android_NativeDiffusionGenerator_nativeReleaseContext(
    JNIEnv*, jobject, jlong contextHandle) {
    auto* ctx = reinterpret_cast<sd_ctx_t*>(contextHandle);
    if (ctx != nullptr) free_sd_ctx(ctx);
}
