// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BroadcastReceiverBoot extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        Global.moveStorage(); // this can come before Global hears that the phone is unlocked
        Global.getSettings();
        Logs.myLog("BroadcastReceiver - " + intent.getAction(), 2);

        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            ServiceFW.replace(context);
        } else if (Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(intent.getAction()) // before the user unlocks the phone
                || Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            ServiceFW.boot(context);
        }
    }
}
