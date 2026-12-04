#include <jni.h>
#include <android/log.h>
#include <cstdint>
#include <vector>
#include "stable-diffusion.h"

#define LOG_TAG "CapCeroDiffusion"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

extern "C" JNIEXPORT jintArray JNICALL
Java_com_capcero_android_NativeDiffusionGenerator_nativeTxt2Img(
    JNIEnv* env, jobject, jstring jModelPath, jstring jPrompt,
    jint steps, jlong seed, jint width, jint height) {

    const char* modelPath = env->GetStringUTFChars(jModelPath, nullptr);
    const char* prompt = env->GetStringUTFChars(jPrompt, nullptr);
    if (modelPath == nullptr || prompt == nullptr) {
        if (modelPath) env->ReleaseStringUTFChars(jModelPath, modelPath);
        if (prompt) env->ReleaseStringUTFChars(jPrompt, prompt);
        return nullptr;
    }

    sd_ctx_params_t ctxParams;
    sd_ctx_params_init(&ctxParams);
    ctxParams.model_path = modelPath;
    sd_ctx_t* ctx = new_sd_ctx(&ctxParams);
    env->ReleaseStringUTFChars(jModelPath, modelPath);
    if (ctx == nullptr) {
        LOGE("Could not load the Stable Diffusion model");
        env->ReleaseStringUTFChars(jPrompt, prompt);
        return nullptr;
    }

    sd_img_gen_params_t params;
    sd_img_gen_params_init(&params);
    params.prompt = prompt;
    params.negative_prompt = "text, watermark, subtitles, logo, low quality, blurry";
    params.width = width;
    params.height = height;
    params.seed = static_cast<int64_t>(seed);
    params.batch_count = 1;
    params.sample_params.sample_steps = steps;

    sd_image_t* images = nullptr;
    int count = 0;
    const bool ok = generate_image(ctx, &params, &images, &count);
    env->ReleaseStringUTFChars(jPrompt, prompt);

    if (!ok || images == nullptr || count < 1) {
        LOGE("Image generation failed");
        if (images) free_sd_images(images, count);
        free_sd_ctx(ctx);
        return nullptr;
    }

    const sd_image_t& image = images[0];
    const int pixelCount = static_cast<int>(image.width * image.height);
    jintArray result = env->NewIntArray(pixelCount);
    if (result != nullptr) {
        std::vector<jint> pixels(pixelCount);
        for (int i = 0; i < pixelCount; ++i) {
            const uint8_t r = image.data[i * image.channel];
            const uint8_t g = image.channel > 1 ? image.data[i * image.channel + 1] : r;
            const uint8_t b = image.channel > 2 ? image.data[i * image.channel + 2] : r;
            pixels[i] = static_cast<jint>(0xFF000000u | (r << 16) | (g << 8) | b);
        }
        env->SetIntArrayRegion(result, 0, pixelCount, pixels.data());
    }

    free_sd_images(images, count);
    free_sd_ctx(ctx);
    return result;
}
