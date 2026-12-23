// Changed from the original version: see README.md
package com.cristallumnis.eclusa;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;


public class BroadcastReceiverBoot extends BroadcastReceiver {

    @Override
    public void onReceive(Context myContext, Intent intent) {

        Global.moveStorage(); // this can come before Global hears that the phone is unlocked
        Global.getSettings();
        Logs.getLoggingLevel(); // gets level + housekeeping

        Logs.myLog("BroadcastReceiver - onReceive()", 2);

        if ( (intent.getAction() != null))
        {
            Logs.myLog("BroadcastReceiver - Action = " + intent.getAction(),2);
            // The first one comes before the user unlocks the phone, but only since Android 7
            if (intent.getAction().equals("android.intent.action.LOCKED_BOOT_COMPLETED")
                    || intent.getAction().equals("android.intent.action.BOOT_COMPLETED"))
            {
                ServiceFW.boot(myContext);
                return;
            }
            if (intent.getAction().equals("android.intent.action.MY_PACKAGE_REPLACED"))
            {
                ServiceFW.replace(myContext);
            }
        }

    }


}
