package com.masihbakhshpoor.masihmusic;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

// Receives notification / lock-screen button presses and relays them as an
// internal broadcast that the running MainActivity forwards to the player,
// without bringing the app to the foreground.
public class ControlRelay extends BroadcastReceiver {
    public static final String INTERNAL_ACTION = "com.masihbakhshpoor.masihmusic.CONTROL_INTERNAL";

    @Override
    public void onReceive(Context context, Intent intent) {
        String control = intent.getStringExtra(MediaService.EXTRA_CONTROL);
        if (control == null) return;
        Intent internal = new Intent(INTERNAL_ACTION);
        internal.setPackage(context.getPackageName());
        internal.putExtra(MediaService.EXTRA_CONTROL, control);
        context.sendBroadcast(internal);
    }
}
