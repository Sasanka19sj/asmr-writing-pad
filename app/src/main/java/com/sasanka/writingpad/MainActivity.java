package com.sasanka.writingpad;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebSettings;
import android.webkit.WebView;

public class MainActivity extends Activity {
    private WebView web;
    private boolean penHeld = false;
    private Recorder recorder;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUserAgentString(s.getUserAgentString() + " PadApp");
        recorder = new Recorder(getApplicationContext());
        web.addJavascriptInterface(recorder, "PadRec");
        web.setOnLongClickListener(v -> true);
        web.setHapticFeedbackEnabled(false);
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    private void log(String line) {
        web.evaluateJavascript("window.penLog&&penLog('" + line + "')", null);
    }

    private void setHeld(boolean held) {
        if (held == penHeld) return;
        penHeld = held;
        web.evaluateJavascript("window.setPenButton&&setPenButton(" + held + ")", null);
    }

    // Some devices send the pen button as a key press.
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        log("key " + code + " action=" + e.getAction());
        if (code >= 308 && code <= 311) setHeld(e.getAction() == KeyEvent.ACTION_DOWN);
        return super.dispatchKeyEvent(e);
    }

    private boolean isPen(MotionEvent e) {
        int tool = e.getToolType(0);
        return tool == MotionEvent.TOOL_TYPE_STYLUS || tool == MotionEvent.TOOL_TYPE_ERASER;
    }

    // The web view ignores strokes made with the pen button held, so give it a
    // copy of the event with no buttons. The page learns about the button separately.
    private MotionEvent withoutButtons(MotionEvent e) {
        int count = e.getPointerCount();
        int history = e.getHistorySize();
        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[count];
        for (int i = 0; i < count; i++) {
            props[i] = new MotionEvent.PointerProperties();
            e.getPointerProperties(i, props[i]);
            props[i].toolType = MotionEvent.TOOL_TYPE_STYLUS;
            coords[i] = new MotionEvent.PointerCoords();
        }
        MotionEvent copy = null;
        for (int h = 0; h <= history; h++) {
            boolean now = h == history;
            long time = now ? e.getEventTime() : e.getHistoricalEventTime(h);
            for (int i = 0; i < count; i++) {
                if (now) e.getPointerCoords(i, coords[i]);
                else e.getHistoricalPointerCoords(i, h, coords[i]);
            }
            if (copy == null) {
                copy = MotionEvent.obtain(e.getDownTime(), time, e.getAction(), count, props, coords,
                        e.getMetaState(), 0, e.getXPrecision(), e.getYPrecision(), e.getDeviceId(),
                        e.getEdgeFlags(), e.getSource(), e.getFlags());
            } else {
                copy.addBatch(time, coords, e.getMetaState());
            }
        }
        return copy;
    }

    // Tell the page whether the S Pen side button is being held.
    private void readPen(MotionEvent e, boolean samsungButtonAction) {
        int tool = e.getToolType(0);
        if (tool != MotionEvent.TOOL_TYPE_STYLUS && tool != MotionEvent.TOOL_TYPE_ERASER) return;
        int mask = MotionEvent.BUTTON_STYLUS_PRIMARY | MotionEvent.BUTTON_SECONDARY;
        boolean held = samsungButtonAction || tool == MotionEvent.TOOL_TYPE_ERASER
                || (e.getButtonState() & mask) != 0;
        setHeld(held);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        // Some Samsung tablets use their own actions 211-214 (down, up, move, cancel)
        // while the pen button is held. Translate them so the page receives the stroke.
        int action = e.getActionMasked();
        log("touch action=" + action + " tool=" + e.getToolType(0) + " buttons=" + e.getButtonState());
        boolean samsung = action >= 211 && action <= 214;
        if (samsung) e.setAction(action - 211);
        if (!isPen(e)) return super.dispatchTouchEvent(e);
        readPen(e, samsung);
        MotionEvent plain = withoutButtons(e);
        boolean handled = super.dispatchTouchEvent(plain);
        plain.recycle();
        return handled;
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        log("hover action=" + e.getActionMasked() + " tool=" + e.getToolType(0) + " buttons=" + e.getButtonState());
        if (!isPen(e)) return super.dispatchGenericMotionEvent(e);
        readPen(e, false); // pen hovering above the screen
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_BUTTON_PRESS || action == MotionEvent.ACTION_BUTTON_RELEASE) return true;
        MotionEvent plain = withoutButtons(e);
        boolean handled = super.dispatchGenericMotionEvent(plain);
        plain.recycle();
        return handled;
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        // the old sound system can stay silent after the app was in the background
        web.evaluateJavascript("window.resetAudio&&resetAudio()", null);
        hideBars();
    }

    @Override
    protected void onPause() {
        // keep the audio if the app is closed or switched away while recording
        web.evaluateJavascript("window.leaveRecording&&leaveRecording()", null);
        recorder.stop();
        web.onPause();
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) hideBars();
    }

    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
    }
}
