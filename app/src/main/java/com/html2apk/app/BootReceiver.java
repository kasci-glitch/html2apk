package com.html2apk.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Po reštarte telefónu alebo aktualizácii appky znova naplánuje pripomienky. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        Alarms.rescheduleAll(c);
        WidgetProvider.updateAll(c);
    }
}
