// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** Turns the firewall on and off. */
public class Widget1Provider extends AppWidgetProvider {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (Global.TOGGLE.equals(intent.getAction())) {
            if (ServiceFW.attend(context)) {
                Logs.myLog("Widget - the firewall came back when this tap started us", 2);
            } else if (Global.getFirewallState()) {
                Global.sendCommand(Global.FIREWALL_STOP);
            } else if (!ServiceFW.start(context, Global.FIREWALL_WIDGET)) {
                Global.setAskFirst(true);
                context.startActivity(new Intent(context, ActivityMain.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        } else if (AppWidgetManager.ACTION_APPWIDGET_UPDATE.equals(intent.getAction())) {
            for (int id : AppWidgetManager.getInstance(context).getAppWidgetIds(
                    new ComponentName(context, Widget1Provider.class))) {
                update(context, id);
            }
        }
    }

    // What the firewall really does: it can take a while to start, or fail
    static void update(Context context, int id) {
        boolean on = Global.getFirewallState();
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget1_layout);
        views.setImageViewResource(R.id.widget1_icon, on ? R.mipmap.ic_launcher : R.drawable.widget_off);
        views.setContentDescription(R.id.widget1_icon,
                context.getString(on ? R.string.notify_firewall_on : R.string.notify_firewall_off));
        views.setOnClickPendingIntent(R.id.widget1_icon, PendingIntent.getBroadcast(context, id,
                new Intent(context, Widget1Provider.class).setAction(Global.TOGGLE), PendingIntent.FLAG_IMMUTABLE));
        AppWidgetManager.getInstance(context).updateAppWidget(id, views);
    }
}
