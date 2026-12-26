// SPDX-License-Identifier: GPL-3.0-only
// Connects VoiceNative.kt with the TinyASR library.
#define _GNU_SOURCE
#include <jni.h>
#include <sched.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include "tinyasr.h"

#define JNI(name) Java_helium314_keyboard_latin_voice_VoiceNative_##name

static void throw_error(JNIEnv *env, const char *message) {
    jclass type = (*env)->FindClass(env, "java/io/IOException");
    if (type != NULL) (*env)->ThrowNew(env, type, message);
}

// UTF-8 as bytes, because NewStringUTF expects a different encoding for rare characters
static jbyteArray to_bytes(JNIEnv *env, const char *text) {
    if (text == NULL) return NULL;
    const jsize length = (jsize) strlen(text);
    jbyteArray result = (*env)->NewByteArray(env, length);
    if (result != NULL) (*env)->SetByteArrayRegion(env, result, 0, length, (const jbyte *) text);
    return result;
}

// Mixing fast and slow cores makes the recognition slower, so only the fast ones are used.
static int pin_to_big_cores(void) {
    int capacity[CPU_SETSIZE];
    int count = 0, max = 0, big = 0;
    for (; count < CPU_SETSIZE; count++) {
        char path[64];
        snprintf(path, sizeof path, "/sys/devices/system/cpu/cpu%d/cpu_capacity", count);
        FILE *file = fopen(path, "r");
        if (file == NULL) break;
        if (fscanf(file, "%d", &capacity[count]) != 1) capacity[count] = 0;
        fclose(file);
        if (capacity[count] > max) max = capacity[count];
    }
    cpu_set_t set;
    CPU_ZERO(&set);
    for (int i = 0; i < count; i++) {
        if (max > 0 && capacity[i] * 10 >= max * 9) {
            CPU_SET(i, &set);
            big++;
        }
    }
    if (big > 0 && sched_setaffinity(0, sizeof set, &set) != 0) return 0;
    return big;
}

JNIEXPORT jlong JNICALL JNI(load)(JNIEnv *env, jclass type, jobject model, jobject vad) {
    (void) type;
    const uint8_t *model_data = (*env)->GetDirectBufferAddress(env, model);
    const uint8_t *vad_data = (*env)->GetDirectBufferAddress(env, vad);
    if (model_data == NULL || vad_data == NULL) {
        throw_error(env, "model is not readable");
        return 0;
    }
    char error[256] = "";
    tinyasr_models *models = tinyasr_load(model_data, (size_t) (*env)->GetDirectBufferCapacity(env, model),
            vad_data, (size_t) (*env)->GetDirectBufferCapacity(env, vad), error, sizeof error);
    if (models == NULL) throw_error(env, error);
    return (jlong) (intptr_t) models;
}

JNIEXPORT void JNICALL JNI(free)(JNIEnv *env, jclass type, jlong models) {
    (void) env; (void) type;
    tinyasr_free((tinyasr_models *) (intptr_t) models);
}

JNIEXPORT jbyteArray JNICALL JNI(languages)(JNIEnv *env, jclass type, jlong handle) {
    (void) type;
    const tinyasr_models *models = (const tinyasr_models *) (intptr_t) handle;
    char result[1024] = "";
    size_t used = 0;
    const uint32_t count = tinyasr_lang_count(models);
    for (uint32_t i = 0; i < count; i++) {
        const char *language = tinyasr_lang(models, i);
        if (language == NULL || used + strlen(language) + 2 > sizeof result) break;
        used += (size_t) snprintf(result + used, sizeof result - used, i == 0 ? "%s" : "+%s", language);
    }
    return to_bytes(env, result);
}

// Call on the thread that recognizes, before the first session.
JNIEXPORT void JNICALL JNI(useBigCores)(JNIEnv *env, jclass type, jlong models) {
    (void) env; (void) type;
    const int big = pin_to_big_cores();
    tinyasr_set_threads((tinyasr_models *) (intptr_t) models, big > 0 ? (uint32_t) big : 1);
}

JNIEXPORT jlong JNICALL JNI(start)(JNIEnv *env, jclass type, jlong models, jstring language, jboolean low_cpu) {
    (void) type;
    const char *code = (*env)->GetStringUTFChars(env, language, NULL);
    if (code == NULL) return 0;
    char error[256] = "";
    tinyasr_session *session = tinyasr_session_new((const tinyasr_models *) (intptr_t) models, code, NULL, 0,
            low_cpu ? 1 : 0, error, sizeof error);
    (*env)->ReleaseStringUTFChars(env, language, code);
    if (session == NULL) throw_error(env, error);
    return (jlong) (intptr_t) session;
}

JNIEXPORT jbyteArray JNICALL JNI(push)(JNIEnv *env, jclass type, jlong session, jfloatArray samples, jint count) {
    (void) type;
    if (count < 0 || count > (*env)->GetArrayLength(env, samples)) return NULL;
    jfloat *data = (*env)->GetFloatArrayElements(env, samples, NULL);
    if (data == NULL) return NULL;
    const char *events = tinyasr_session_push((tinyasr_session *) (intptr_t) session, data, (size_t) count);
    (*env)->ReleaseFloatArrayElements(env, samples, data, JNI_ABORT);
    return to_bytes(env, events);
}

JNIEXPORT jbyteArray JNICALL JNI(finish)(JNIEnv *env, jclass type, jlong session) {
    (void) type;
    return to_bytes(env, tinyasr_session_finish((tinyasr_session *) (intptr_t) session));
}

JNIEXPORT void JNICALL JNI(end)(JNIEnv *env, jclass type, jlong session) {
    (void) env; (void) type;
    tinyasr_session_free((tinyasr_session *) (intptr_t) session);
}
