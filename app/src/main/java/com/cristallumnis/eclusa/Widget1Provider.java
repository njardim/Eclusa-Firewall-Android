// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;

/** Turns the firewall on and off. */
public class Widget1Provider extends StateWidget {

    // What the firewall really does: it can take a while to start, or fail
    @Override
    void update(Context context, int id) {
        boolean on = Global.getFirewallState();
        show(context, id, Icon.createWithResource(context, on ? R.mipmap.ic_launcher : R.drawable.widget_off),
                on ? ON : OFF, context.getString(on ? R.string.notify_firewall_on : R.string.notify_firewall_off),
                new Intent(context, ActivityConfirm.class));
    }
}
