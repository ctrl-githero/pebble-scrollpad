package com.caliperman.videoremote;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.WindowManager;

/**
 * Gesture injection only. Does not read window content.
 * next = swipe up, prev = swipe down, tap = tap center,
 * like = double-tap center. Works in any short-video app.
 */
public class RemoteService extends AccessibilityService {
    private static final String TAG = "VideoRemote";
    public static volatile RemoteService instance;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        CmdServer.ensureStarted(this);
        KeepAliveService.start(this);
        Log.i(TAG, "Accessibility service connected");
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        if (instance == this) instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { /* not used */ }

    @Override
    public void onInterrupt() { /* not used */ }

    private DisplayMetrics metrics() {
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        DisplayMetrics dm = new DisplayMetrics();
        if (wm != null) wm.getDefaultDisplay().getRealMetrics(dm);
        return dm;
    }

    public boolean perform(String cmd) {
        DisplayMetrics dm = metrics();
        float cx = dm.widthPixels / 2f;
        float h = dm.heightPixels;
        switch (cmd) {
            case "next":  // swipe up: 70% -> 30% height
                return swipe(cx, h * 0.72f, cx, h * 0.22f, 300);
            case "prev":  // swipe down: 30% -> 70% height
                return swipe(cx, h * 0.28f, cx, h * 0.78f, 300);
            case "tap":
                return tap(cx, h * 0.50f, 0);
            case "like":
                return doubleTap(cx, h * 0.50f);
            default:
                return false;
        }
    }

    private boolean swipe(float x1, float y1, float x2, float y2, long durationMs) {
        Path path = new Path();
        path.moveTo(x1, y1);
        // Slight curve + intermediate points: straight 2-point paths at
        // high speed read as synthetic to short-video touch handling.
        float mx = (x1 + x2) / 2f + 12f;
        float my = (y1 + y2) / 2f;
        path.quadTo(mx, my, x2, y2);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, durationMs))
                .build();
        return dispatchGesture(gesture, new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription g) {
                Diag.lastGestureResult = "completed " + Diag.now(); Diag.persist();
            }
            @Override public void onCancelled(GestureDescription g) {
                Diag.lastGestureResult = "CANCELLED " + Diag.now(); Diag.persist();
            }
        }, null);
    }

    private boolean tap(float x, float y, long startDelayMs) {
        Path path = new Path();
        path.moveTo(x, y);
        path.lineTo(x + 1f, y + 1f);  // tiny movement, real finger jitter
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, startDelayMs, 100))
                .build();
        return dispatchGesture(gesture, new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription g) {
                Diag.lastGestureResult = "completed " + Diag.now(); Diag.persist();
            }
            @Override public void onCancelled(GestureDescription g) {
                Diag.lastGestureResult = "CANCELLED " + Diag.now(); Diag.persist();
            }
        }, null);
    }

    private boolean doubleTap(float x, float y) {
        // One gesture, two strokes: 100ms tap, 130ms gap, 100ms tap.
        // Two separate dispatchGesture calls can cancel each other.
        Path p1 = new Path(); p1.moveTo(x, y); p1.lineTo(x + 1f, y + 1f);
        Path p2 = new Path(); p2.moveTo(x, y); p2.lineTo(x + 1f, y + 1f);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p1, 0, 100))
                .addStroke(new GestureDescription.StrokeDescription(p2, 230, 100))
                .build();
        return dispatchGesture(gesture, new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription g) {
                Diag.lastGestureResult = "completed " + Diag.now(); Diag.persist();
            }
            @Override public void onCancelled(GestureDescription g) {
                Diag.lastGestureResult = "CANCELLED " + Diag.now(); Diag.persist();
            }
        }, null);
    }
}
