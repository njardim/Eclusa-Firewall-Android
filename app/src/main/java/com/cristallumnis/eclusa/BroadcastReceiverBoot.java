// Changed from the original version: see README.md
package com.cristallumnis.eclusa;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;


public class BroadcastReceiverBoot extends BroadcastReceiver {

    @Override
    public void onReceive(Context myContext, Intent intent) {

        Global.getSettings();
        Logs.getLoggingLevel(); // gets level + housekeeping

        Logs.myLog("BroadcastReceiver - onReceive()", 2);

        if ( (intent.getAction() != null))
        {
            Logs.myLog("BroadcastReceiver - Action = " + intent.getAction(),2);
            if (intent.getAction().equals("android.intent.action.BOOT_COMPLETED"))
            {
                if (Global.settingsEnableBoot)
                {
                    ServiceFW.boot(myContext);
                } // otherwise do nothing
                return;
            }
            if (intent.getAction().equals("android.intent.action.MY_PACKAGE_REPLACED"))
            {
                ServiceFW.replace(myContext);
            }
        }

    }


}
