// JNI side of the Castlevania launcher's GameActivity (android/castlevania/java/.../GameActivity.java): the Java
// overlay draws the touch controls with the app's art and the runtime hit-tests the same layout.
//   nativeSetLayout(float[])   count, then {bit, x, y, r} per button (ControlLayout.toNative): the hit-test layout
//   nativeLayout()             {window w, h, 0, 0, button count}: count 0 keeps the runtime's own drawing
//   nativeSetJavaControls(b)   true: the Java overlay draws, the present pass draws nothing
//   nativeState()              touch_state() (touch_layout.h): what the overlay highlights; the menu button opens
//                              the launcher's in-game menu
//   nativeFrameStats()         {presents so far, last present intervals in ms...} for the FPS overlay
#include <jni.h>

#include <vector>

#include "platform.h"
#include "touch_layout.h"

using namespace nx::plat;

#define JNI_FN(name) Java_io_github_belmantegu_castlevaniarecomp_GameActivity_##name

extern "C" {

JNIEXPORT jboolean JNICALL JNI_FN(nativeSetLayout)(JNIEnv* env, jclass, jfloatArray arr) {
    if (!arr) return JNI_FALSE;
    jsize len = env->GetArrayLength(arr);
    std::vector<float> v(size_t(len > 0 ? len : 0));
    if (len > 0) env->GetFloatArrayRegion(arr, 0, len, v.data());
    if (v.empty()) return JNI_FALSE;
    size_t n = size_t(v[0]);
    if (n == 0 || n > 32 || v.size() < 1 + 4 * n) return JNI_FALSE;
    std::vector<TouchButton> b;
    for (size_t i = 0; i < n; i++) {
        int bit = int(v[1 + 4 * i]);
        if (bit < 0 || bit > 31) continue;
        b.push_back({v[2 + 4 * i], v[3 + 4 * i], v[4 + 4 * i], 1ull << bit});
    }
    if (b.empty()) return JNI_FALSE;
    touch_set_layout(b.data(), b.size());
    return JNI_TRUE;
}

JNIEXPORT jfloatArray JNICALL JNI_FN(nativeLayout)(JNIEnv* env, jclass) {
    size_t n = 0;
    touch_buttons(n);
    uint32_t w = 0, h = 0;
    window_size(w, h);
    float out[5] = {float(w), float(h), 0.f, 0.f, float(n)};
    jfloatArray arr = env->NewFloatArray(5);
    if (arr) env->SetFloatArrayRegion(arr, 0, 5, out);
    return arr;
}

JNIEXPORT void JNICALL JNI_FN(nativeSetJavaControls)(JNIEnv*, jclass, jboolean on) { touch_set_java_draws(on); }

JNIEXPORT jfloatArray JNICALL JNI_FN(nativeState)(JNIEnv* env, jclass) {
    float out[7 + 32];
    size_t n = touch_state(out, sizeof out / sizeof out[0]);
    if (!n) return nullptr;
    jfloatArray arr = env->NewFloatArray(jsize(n));
    if (arr) env->SetFloatArrayRegion(arr, 0, jsize(n), out);
    return arr;
}

JNIEXPORT jfloatArray JNICALL JNI_FN(nativeFrameStats)(JNIEnv* env, jclass) {
    float out[1 + 64];
    uint64_t count = 0;
    size_t n = frame_history(out + 1, 64, count);
    out[0] = float(count);
    jfloatArray arr = env->NewFloatArray(jsize(1 + n));
    if (arr) env->SetFloatArrayRegion(arr, 0, jsize(1 + n), out);
    return arr;
}

}  // extern "C"
