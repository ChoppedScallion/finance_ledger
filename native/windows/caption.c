#include <jawt_md.h>
#include <dwmapi.h>

/* Java ARGB to Windows COLORREF. */
static COLORREF color(jint argb) {
    return RGB((argb >> 16) & 255, (argb >> 8) & 255, argb & 255);
}

JNIEXPORT void JNICALL Java_com_finance_ui_swing_WindowCaption_apply(
        JNIEnv *env, jclass type, jobject frame, jint background, jint foreground) {
    (void)type;
    JAWT awt = {0};
    awt.version = JAWT_VERSION_1_4;
    if (!JAWT_GetAWT(env, &awt)) return;
    JAWT_DrawingSurface *surface = awt.GetDrawingSurface(env, frame);
    if (!surface) return;
    HWND window = NULL;
    if (!(surface->Lock(surface) & JAWT_LOCK_ERROR)) {
        JAWT_DrawingSurfaceInfo *info = surface->GetDrawingSurfaceInfo(surface);
        if (info) {
            JAWT_Win32DrawingSurfaceInfo *win = info->platformInfo;
            if (win) window = win->hwnd;
            surface->FreeDrawingSurfaceInfo(info);
        }
        surface->Unlock(surface);
    }
    awt.FreeDrawingSurface(surface);
    if (!window) return;
    COLORREF bg = color(background), fg = color(foreground);
    if (SUCCEEDED(DwmSetWindowAttribute(window, DWMWA_CAPTION_COLOR, &bg, sizeof(bg)))) {
        DwmSetWindowAttribute(window, DWMWA_TEXT_COLOR, &fg, sizeof(fg));
    }
}
