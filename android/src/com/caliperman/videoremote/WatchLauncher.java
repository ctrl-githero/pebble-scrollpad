package com.caliperman.videoremote;

import android.content.Context;
import android.content.Intent;

/** v0.5.3: PebbleKit2 startAppOnTheWatch IPC is blocked on Honor
 *  (service visible, bind never calls back — verified v0.5.1/v0.5.2),
 *  so notification tap now broadcasts an Intent that MacroDroid's
 *  "Intent Received" trigger listens for; the macro UI-clicks through
 *  the Pebble app (我的应用 -> ScrollPad -> 启动应用) to launch the
 *  watchapp. Send both an implicit broadcast and a copy explicitly
 *  targeted at MacroDroid's package, since Android 8+ restricts
 *  implicit broadcasts to manifest-registered receivers. */
public final class WatchLauncher {
    public static final String ACTION_LAUNCH_WATCH =
            "com.caliperman.scrollpad.LAUNCH_WATCH";
    private static final String MACRODROID_PACKAGE =
            "com.arlosoft.macrodroid";

    private WatchLauncher() {}

    public static void launch(Context ctx, String source) {
        Context app = ctx.getApplicationContext();
        String result;
        try {
            Intent implicit = new Intent(ACTION_LAUNCH_WATCH);
            implicit.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            implicit.putExtra("source", source);
            app.sendBroadcast(implicit);

            Intent explicit = new Intent(ACTION_LAUNCH_WATCH);
            explicit.setPackage(MACRODROID_PACKAGE);
            explicit.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            explicit.putExtra("source", source);
            app.sendBroadcast(explicit);

            result = "broadcast sent (" + source + ")";
        } catch (Throwable t) {
            result = "broadcast ERROR " + t.getClass().getSimpleName()
                    + ": " + t.getMessage() + " (" + source + ")";
        }
        Diag.launchResult = result + " " + Diag.now();
        Diag.persist();
    }
}
