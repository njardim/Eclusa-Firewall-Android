// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.widget.RemoteViews;

/** Turns the firewall on and off. */
public class Widget1Provider extends StateWidget {

    // What the firewall really does: it can take a while to start, or fail
    @Override
    RemoteViews draw(Context context, int id) {
        boolean on = Global.getFirewallState();
        return draw(context, id, Icon.createWithResource(context, on ? R.mipmap.ic_launcher : R.drawable.widget_off),
                0, context.getString(R.string.app_name),
                context.getString(on ? R.string.notify_firewall_on : R.string.notify_firewall_off),
                new Intent(context, ActivityConfirm.class));
    }
}
