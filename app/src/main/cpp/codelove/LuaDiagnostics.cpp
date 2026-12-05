// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

// CodeLove editor-only diagnostic bridge, GPL-3.0-only.
#include <jni.h>
#include <cstddef>
extern "C" {
#include <lua.h>
#include <lauxlib.h>
}

namespace {
void fail(JNIEnv *env, const char *message) {
    jclass exception = env->FindClass("java/lang/IllegalStateException");
    if (exception) env->ThrowNew(exception, message);
}
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_org_love2d_android_CodeLoveLuaDiagnostics_nativeCheck(JNIEnv *env, jclass, jbyteArray source) {
    if (!source) {
        fail(env, "Missing Lua source");
        return nullptr;
    }
    const jsize length = env->GetArrayLength(source);
    if (length > 512 * 1024) {
        fail(env, "Lua source exceeds editor limit");
        return nullptr;
    }
    lua_State *state = luaL_newstate();
    if (!state) {
        fail(env, "Could not allocate Lua parser");
        return nullptr;
    }
    jbyte *bytes = length ? env->GetByteArrayElements(source, nullptr) : nullptr;
    if (length && !bytes) {
        lua_close(state);
        return nullptr;
    }
    // Text mode only. Never open Lua libraries, call the chunk or run game code.
    int status = luaL_loadbufferx(state,
            length ? reinterpret_cast<const char *>(bytes) : "",
            static_cast<size_t>(length), "@codelove-source", "t");
    if (bytes) env->ReleaseByteArrayElements(source, bytes, JNI_ABORT);
    jbyteArray result = nullptr;
    if (status == LUA_ERRSYNTAX) {
        size_t count = 0;
        const char *message = lua_tolstring(state, -1, &count);
        if (message && count <= 8192) {
            result = env->NewByteArray(static_cast<jsize>(count));
            if (result && count) {
                env->SetByteArrayRegion(result, 0, static_cast<jsize>(count),
                        reinterpret_cast<const jbyte *>(message));
            }
        } else {
            fail(env, "Invalid Lua parser diagnostic");
        }
    } else if (status != 0) {
        fail(env, "Lua parser could not check the source");
    }
    lua_close(state);
    return result;
}
