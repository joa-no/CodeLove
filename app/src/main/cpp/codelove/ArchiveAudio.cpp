// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

#include <jni.h>
#include <AL/alc.h>

// Match LÖVE's Android pauseContext without retaining a device across restarts.
extern "C" JNIEXPORT jboolean JNICALL
Java_org_love2d_android_GameActivity_nativeSetArchiveAudioPaused(JNIEnv *, jclass, jboolean paused)
{
    auto *context = alcGetCurrentContext();
    if (!context)
        return JNI_FALSE;

    auto *device = alcGetContextsDevice(context);
    if (!device || !alcIsExtensionPresent(device, "ALC_SOFT_pause_device"))
        return JNI_FALSE;

    using Control = void (ALC_APIENTRY *)(ALCdevice *);
    auto control = reinterpret_cast<Control>(alcGetProcAddress(device,
        paused ? "alcDevicePauseSOFT" : "alcDeviceResumeSOFT"));
    if (!control)
        return JNI_FALSE;

    control(device);
    return JNI_TRUE;
}
