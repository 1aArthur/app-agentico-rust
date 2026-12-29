// Ponte JNI minima: carrega a biblioteca Rust e expoe o ciclo de vida.
// A implementacao completa do renderer Bevy no Android (winit/GameActivity)
// e ligada aqui quando o alvo Android estiver disponivel com o NDK.
// Nada neste arquivo concede permissao ou finge validacao em dispositivo.
#include <jni.h>
#include <android/log.h>

#define LOG_TAG "agent_3d_bridge"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

extern "C" {

// Chamado por MainActivity.nativeInit
JNIEXPORT jlong JNICALL
Java_br_com_cue_agentico_MainActivity_nativeInit(JNIEnv* env, jobject thiz, jobject surface) {
    (void)env; (void)thiz; (void)surface;
    LOGI("nativeInit: renderer Rust ainda nao ligado (requer NDK + alvo Android)");
    return 0L; // handle 0 = nao inicializado (honesto ate a integracao real)
}

JNIEXPORT void JNICALL
Java_br_com_cue_agentico_MainActivity_nativeResume(JNIEnv* env, jobject thiz, jlong handle) {
    (void)env; (void)thiz; (void)handle;
}

JNIEXPORT void JNICALL
Java_br_com_cue_agentico_MainActivity_nativePause(JNIEnv* env, jobject thiz, jlong handle) {
    (void)env; (void)thiz; (void)handle;
}

JNIEXPORT void JNICALL
Java_br_com_cue_agentico_MainActivity_nativeDestroy(JNIEnv* env, jobject thiz, jlong handle) {
    (void)env; (void)thiz; (void)handle;
}

} // extern "C"
