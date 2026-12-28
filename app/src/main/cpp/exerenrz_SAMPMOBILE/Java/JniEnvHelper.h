#pragma once

#include <jni.h>

namespace ExSAMP {

// Returns a JNIEnv for the current thread. If the thread was not attached yet,
// it is attached once and automatically detached by a thread_local guard when
// the thread exits. Threads that were already attached by ART are left alone.
inline JNIEnv* GetJniEnv(JavaVM* vm) {
    if (!vm) return nullptr;

    struct ThreadDetachGuard {
        JavaVM* attachedVm = nullptr;
        ~ThreadDetachGuard() {
            if (attachedVm) {
                attachedVm->DetachCurrentThread();
            }
        }
    };
    thread_local ThreadDetachGuard guard;

    JNIEnv* env = nullptr;
    jint res = vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6);
    if (res == JNI_OK) {
        return env;
    }
    if (res != JNI_EDETACHED) {
        return nullptr;
    }
    if (vm->AttachCurrentThread(&env, nullptr) != JNI_OK || !env) {
        return nullptr;
    }
    guard.attachedVm = vm;
    return env;
}

} // namespace ExSAMP
