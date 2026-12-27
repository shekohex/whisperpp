/*
 * JNI bridge between the app and tinyasr / tinylid (https://github.com/dkaraush/tinyasr and /tinylid,
 * GPL-3.0-or-later). The detection calls are adapted from Telegram for Android's TMessagesProj/jni/tinylid_jni.c
 * (GPL-2.0-or-later).
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Kotlin side: com.github.shekohex.whisperpp.asr.TinyAsr. The tinyasr calls are made from one thread, the tinylid calls from
 * another. Models are files the app downloaded and checked (SpeechModels); none ship in the APK.
 * Results cross JNI as UTF-8 bytes: NewStringUTF would reject four-byte characters.
 */
#define _GNU_SOURCE
#include <android/log.h>
#include <jni.h>
#include <sched.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

#include "tinyasr.h"
#include "tinylid.h"

#define JNI(name) Java_com_github_shekohex_whisperpp_asr_TinyAsr_##name

static double monotonic_seconds(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return (double) t.tv_sec + (double) t.tv_nsec * 1e-9;
}

/* The calling thread moves to the fastest cluster; the engine's worker threads inherit it. 0: unknown, nothing pinned. */
static int pin_to_big_cores(void) {
    int cap[CPU_SETSIZE], n = 0, max = 0, big = 0;
    for (; n < CPU_SETSIZE; n++) {
        char path[64];
        snprintf(path, sizeof path, "/sys/devices/system/cpu/cpu%d/cpu_capacity", n);
        FILE *f = fopen(path, "r");
        if (f == NULL) break;
        if (fscanf(f, "%d", &cap[n]) != 1) cap[n] = 0;
        fclose(f);
        if (cap[n] > max) max = cap[n];
    }
    if (max <= 0) return 0;
    int threshold = 9;
    for (;;) {
        cpu_set_t set;
        CPU_ZERO(&set);
        big = 0;
        for (int i = 0; i < n; i++) {
            if (cap[i] * 10 >= max * threshold) {
                CPU_SET(i, &set);
                big++;
            }
        }
        /* one prime core alone is slower than it and the next cluster */
        if (big >= 2 || threshold <= 6) {
            sched_setaffinity(0, sizeof set, &set);
            return big;
        }
        threshold = 6;
    }
}

static jbyteArray bytes_of(JNIEnv *env, const char *s) {
    if (s == NULL) return NULL;
    jsize len = (jsize) strlen(s);
    jbyteArray out = (*env)->NewByteArray(env, len);
    if (out != NULL) (*env)->SetByteArrayRegion(env, out, 0, len, (const jbyte *) s);
    return out;
}

static void fail(JNIEnv *env, const char *reason) {
    jclass cls = (*env)->FindClass(env, "java/lang/IllegalStateException");
    if (cls != NULL) (*env)->ThrowNew(env, cls, reason);
}

/* A whole file on the heap (the caller frees it); NULL when it can't be read. */
static uint8_t *read_file(JNIEnv *env, jstring path, size_t *len) {
    const char *name = (*env)->GetStringUTFChars(env, path, NULL);
    FILE *f = fopen(name, "rb");
    (*env)->ReleaseStringUTFChars(env, path, name);
    if (f == NULL) return NULL;
    uint8_t *data = NULL;
    if (fseek(f, 0, SEEK_END) == 0) {
        long size = ftell(f);
        if (size > 0 && fseek(f, 0, SEEK_SET) == 0 && (data = malloc((size_t) size)) != NULL) {
            if (fread(data, 1, (size_t) size, f) == (size_t) size) {
                *len = (size_t) size;
            } else {
                free(data);
                data = NULL;
            }
        }
    }
    fclose(f);
    return data;
}

/* para: tinypar's paragraph model, or null. A bad one costs the paragraphs, not the text. */
JNIEXPORT jlong JNICALL JNI(nativeLoad)(JNIEnv *env, jobject self, jstring model, jstring vad, jstring para) {
    (void) self;
    int big = pin_to_big_cores();
    char err[256] = "speech model unreadable";
    size_t model_len = 0, vad_len = 0;
    uint8_t *model_data = read_file(env, model, &model_len);
    uint8_t *vad_data = read_file(env, vad, &vad_len);
    tinyasr_models *models = NULL;
    if (model_data != NULL && vad_data != NULL) {
        models = tinyasr_load(model_data, model_len, vad_data, vad_len, err, sizeof err); /* copies both */
    }
    free(model_data);
    free(vad_data);
    if (models == NULL) {
        fail(env, err);
        return 0;
    }
    if (para != NULL) {
        size_t para_len = 0;
        uint8_t *para_data = read_file(env, para, &para_len);
        if (para_data == NULL || !tinyasr_set_para(models, para_data, para_len, err, sizeof err)) {
            __android_log_print(ANDROID_LOG_WARN, "Speech", "no paragraphs: %s", para_data == NULL ? "unreadable" : err);
        }
        free(para_data);
    }
    tinyasr_set_threads(models, big > 4 ? 4 : big > 0 ? (uint32_t) big : 2);
    return (jlong) (intptr_t) models;
}

JNIEXPORT void JNICALL JNI(nativeFree)(JNIEnv *env, jobject self, jlong models) {
    (void) env;
    (void) self;
    tinyasr_free((tinyasr_models *) (intptr_t) models);
}

/* 16-bit samples from the microphone as the [-1, 1] floats the engine takes; NULL if out of memory. */
static float *floats_of(JNIEnv *env, jshortArray pcm, jsize count) {
    float *out = malloc(sizeof(float) * (size_t) (count > 0 ? count : 1));
    if (out == NULL) return NULL;
    jshort *samples = (*env)->GetShortArrayElements(env, pcm, NULL);
    for (jsize i = 0; i < count; i++) out[i] = (float) samples[i] / 32768.0f;
    (*env)->ReleaseShortArrayElements(env, pcm, samples, JNI_ABORT);
    return out;
}

/* A live session in `langs` ("en" or "en,ru", of the model's codes), starting in `start`. */
JNIEXPORT jlong JNICALL JNI(nativeSessionNew)(JNIEnv *env, jobject self, jlong models, jstring langs, jstring start,
                                              jint beam, jboolean low_cpu) {
    (void) self;
    const char *list = (*env)->GetStringUTFChars(env, langs, NULL);
    const char *first = (*env)->GetStringUTFChars(env, start, NULL);
    tinyasr_session *session = tinyasr_session_new((const tinyasr_models *) (intptr_t) models, list, first,
                                                   monotonic_seconds, (uint32_t) beam, low_cpu ? 1 : 0);
    (*env)->ReleaseStringUTFChars(env, langs, list);
    (*env)->ReleaseStringUTFChars(env, start, first);
    if (session == NULL) fail(env, "no speech session");
    return (jlong) (intptr_t) session;
}

JNIEXPORT jbyteArray JNICALL JNI(nativeSessionPush)(JNIEnv *env, jobject self, jlong session, jshortArray pcm,
                                                    jint count) {
    (void) self;
    float *audio = floats_of(env, pcm, count);
    if (audio == NULL) return NULL;
    jbyteArray out = bytes_of(env, tinyasr_session_push((tinyasr_session *) (intptr_t) session, audio, (size_t) count));
    free(audio);
    return out;
}

JNIEXPORT void JNICALL JNI(nativeSessionFree)(JNIEnv *env, jobject self, jlong session) {
    (void) env;
    (void) self;
    tinyasr_session_free((tinyasr_session *) (intptr_t) session);
}

/* The full-context pass over a whole recording (copied by the library), in `langs`: each piece is the surest one's. */
JNIEXPORT jlong JNICALL JNI(nativeFileNew)(JNIEnv *env, jobject self, jlong models, jshortArray pcm, jint count,
                                           jstring langs, jint beam) {
    (void) self;
    float *audio = floats_of(env, pcm, count);
    if (audio == NULL) {
        fail(env, "out of memory");
        return 0;
    }
    const char *list = (*env)->GetStringUTFChars(env, langs, NULL);
    tinyasr_file *file = tinyasr_file_new((const tinyasr_models *) (intptr_t) models, audio, (size_t) count, list,
                                          (uint32_t) beam);
    (*env)->ReleaseStringUTFChars(env, langs, list);
    free(audio);
    if (file == NULL) fail(env, "no speech recognition");
    return (jlong) (intptr_t) file;
}

JNIEXPORT jbyteArray JNICALL JNI(nativeFileNext)(JNIEnv *env, jobject self, jlong file) {
    (void) self;
    return bytes_of(env, tinyasr_file_next((tinyasr_file *) (intptr_t) file));
}

JNIEXPORT void JNICALL JNI(nativeFileFree)(JNIEnv *env, jobject self, jlong file) {
    (void) env;
    (void) self;
    tinyasr_file_free((tinyasr_file *) (intptr_t) file);
}

JNIEXPORT jlong JNICALL JNI(nativeLidLoad)(JNIEnv *env, jobject self, jstring path) {
    (void) self;
    size_t len = 0;
    uint8_t *data = read_file(env, path, &len);
    TinylidModel *model = data != NULL ? tinylid_load(data, len) : NULL; /* copies */
    free(data);
    if (model == NULL) fail(env, "language detection model not usable");
    return (jlong) (intptr_t) model;
}

JNIEXPORT void JNICALL JNI(nativeLidFree)(JNIEnv *env, jobject self, jlong lid) {
    (void) env;
    (void) self;
    tinylid_free((TinylidModel *) (intptr_t) lid);
}

/* The codes of the classes, in the order of the probabilities. */
JNIEXPORT jobjectArray JNICALL JNI(nativeLidLanguages)(JNIEnv *env, jobject self, jlong lid) {
    (void) self;
    const TinylidModel *model = (const TinylidModel *) (intptr_t) lid;
    const uint32_t n = tinylid_num_languages(model);
    jobjectArray out = (*env)->NewObjectArray(env, (jsize) n, (*env)->FindClass(env, "java/lang/String"), NULL);
    for (uint32_t i = 0; i < n; i++) {
        jstring code = (*env)->NewStringUTF(env, tinylid_language(model, i));
        (*env)->SetObjectArrayElement(env, out, (jsize) i, code);
        (*env)->DeleteLocalRef(env, code);
    }
    return out;
}

/* Probabilities over the classes, limited to the comma-separated `langs`: a language outside them gives its
   probability to its closest listed one (uk -> ru), else to "other". */
JNIEXPORT jboolean JNICALL JNI(nativeLidPredict)(JNIEnv *env, jobject self, jlong lid, jshortArray pcm, jint count,
                                                 jstring langs, jfloatArray probs) {
    (void) self;
    const TinylidModel *model = (const TinylidModel *) (intptr_t) lid;
    if (model == NULL || (uint32_t) (*env)->GetArrayLength(env, probs) < tinylid_num_languages(model)) return JNI_FALSE;
    float *audio = floats_of(env, pcm, count);
    if (audio == NULL) return JNI_FALSE;
    jfloat *out = (*env)->GetFloatArrayElements(env, probs, NULL);
    int32_t result = tinylid_predict(model, audio, (size_t) count, 16000, 0, out);
    if (result == 0) {
        const char *list = (*env)->GetStringUTFChars(env, langs, NULL);
        result = tinylid_restrict(model, out, list, out);
        (*env)->ReleaseStringUTFChars(env, langs, list);
    }
    (*env)->ReleaseFloatArrayElements(env, probs, out, 0);
    free(audio);
    return result == 0 ? JNI_TRUE : JNI_FALSE;
}
