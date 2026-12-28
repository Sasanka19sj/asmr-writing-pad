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
        readPen(e, samsung);
        return super.dispatchTouchEvent(e);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        log("hover action=" + e.getActionMasked() + " tool=" + e.getToolType(0) + " buttons=" + e.getButtonState());
        readPen(e, false); // pen hovering above the screen
        return super.dispatchGenericMotionEvent(e);
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        hideBars();
    }

    @Override
    protected void onPause() {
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
