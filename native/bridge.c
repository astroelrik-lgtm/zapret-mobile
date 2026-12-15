// SPDX-License-Identifier: GPL-3.0-only
// One native proxy per process. Only the worker frees an active session.
#include <jni.h>
#include <pthread.h>
#include <stdlib.h>
#include <string.h>
#include "byedpi/proxy.h"
#include "byedpi/params.h"
#include "main.h"
#include "utils.h"
#define JNI(name) Java_io_github_dovecoteescapee_byedpi_core_ByeDpiProxy_##name
static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
static int control = -1;
static char **args;
static int count;
unsigned char session_key[32];

// These JNI references stay on the one Java thread running event_loop.
static JNIEnv *loop_env;
static jobject loop_proxy;
static jmethodID dns_method;
static jmethodID profile_method;
int vpn_profile(const char *host, int n) {
    if (!profile_method || !host || n < 1 || n > 253) return 0;
    char name[254];
    for (int i=0; i<n; i++) {
        unsigned char c = (unsigned char)host[i];
        if (c < 33 || c > 126) return 0;
        name[i] = (char)c;
    }
    name[n] = 0;
    JNIEnv *env = loop_env;
    jstring value = (*env)->NewStringUTF(env, name);
    int result = 0;
    if (value) {
        result = (*env)->CallIntMethod(env, loop_proxy, profile_method, value);
        (*env)->DeleteLocalRef(env, value);
    }
    if ((*env)->ExceptionCheck(env)) { (*env)->ExceptionClear(env); return 0; }
    return result >= 0 && result < params.profile_count ? result : 0;
}
void vpn_dns(int fd, const char *packet, int length) {
    if (!dns_method || length < 22 || length > 4106) return;
    JNIEnv *env = loop_env;
    jbyteArray bytes = (*env)->NewByteArray(env, length);
    if (bytes) {
        (*env)->SetByteArrayRegion(env, bytes, 0, length, (const jbyte *)packet);
        (*env)->CallVoidMethod(env, loop_proxy, dns_method, (jint)fd, bytes);
        (*env)->DeleteLocalRef(env, bytes);
    }
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
}

static void cleanup(void) {
    if (control >= 0) close(control);
    control = -1;
    memset(session_key,0,sizeof(session_key));
    reset_params();
    for (int i = 0; i < count; ++i) free(args[i]);
    free(args);
    args = NULL;
    count = 0;
}
JNIEXPORT jint JNI_OnLoad(JavaVM *vm, void *reserved) {
    default_params = params;
    return JNI_VERSION_1_6;
}
JNIEXPORT jint JNICALL JNI(jniCreateSocketWithCommandLine)(JNIEnv *env, jobject self, jobjectArray argv, jbyteArray secret) {
    pthread_mutex_lock(&lock);
    int fd = -1;
    if (control >= 0) goto done;
    int n = (*env)->GetArrayLength(env, argv);
    if (n < 1 || n > 4096) goto done;
    if (!secret || (*env)->GetArrayLength(env, secret)!=32) goto done;
    (*env)->GetByteArrayRegion(env,secret,0,32,(jbyte *)session_key);
    args = calloc(n + 1, sizeof(char *));
    if (!args) goto done;
    for (int i = 0; i < n; ++i) {
        jstring value = (*env)->GetObjectArrayElement(env, argv, i);
        if (!value) goto fail;
        const char *s = (*env)->GetStringUTFChars(env, value, NULL);
        if (!s) goto fail;
        args[i] = strdup(s);
        (*env)->ReleaseStringUTFChars(env, value, s);
        (*env)->DeleteLocalRef(env, value);
        if (!args[i]) goto fail;
        ++count;
    }
    if (parse_args(n, args) < 0) goto fail;
    fd = listen_socket((struct sockaddr_ina *)&params.laddr);
    if (fd < 0) goto fail;
    control = dup(fd);
    if (control >= 0) goto done;
    close(fd);
    fd = -1;
fail:
    cleanup();
done:
    pthread_mutex_unlock(&lock);
    return fd;
}
JNIEXPORT jint JNICALL JNI(jniStartProxy)(JNIEnv *env, jobject self, jint fd) {
    loop_env = env;
    loop_proxy = self;
    jclass cls = (*env)->GetObjectClass(env, self);
    dns_method = (*env)->GetMethodID(env, cls, "onDns", "(I[B)V");
    profile_method = (*env)->GetMethodID(env, cls, "onProfile", "(Ljava/lang/String;)I");
    NOT_EXIT = 1;
    int rc = event_loop(fd);
    dns_method = NULL;
    profile_method = NULL;
    loop_proxy = NULL;
    loop_env = NULL;
    pthread_mutex_lock(&lock);
    cleanup();
    pthread_mutex_unlock(&lock);
    return rc;
}
JNIEXPORT jint JNICALL JNI(jniStopProxy)(JNIEnv *env, jobject self, jint fd) {
    pthread_mutex_lock(&lock);
    int rc = control < 0 ? 0 : shutdown(control, SHUT_RDWR);
    pthread_mutex_unlock(&lock);
    return rc;
}
