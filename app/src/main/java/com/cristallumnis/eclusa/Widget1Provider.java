// Changed from the original version: see README.md
package com.cristallumnis.eclusa;

import androidx.core.app.PendingIntentCompat;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;


public class Widget1Provider extends AppWidgetProvider {

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);

        Logs.myLog("Widget1 - onReceive() - Action = " + intent.getAction(),4);

        // Toggle the firewall - via specific targeted Intent
        if (Global.TOGGLE.equals(intent.getAction())) {
            // Do the ACTION - do not care which widget1 instance triggered it
            if (Global.getFirewallState()) {
                Logs.myLog("Widget1 - onReceive() - Action - Turn off",4);
                Global.sendCommand(Global.FIREWALL_STOP);
            } else {
                Logs.myLog("Widget1 - onReceive() - Action - Start as a foreground service",4);
                if (ServiceFW.start(context, Global.FIREWALL_WIDGET)) {
                    updateGUIAll(context, true);
                }
            }
            // No need to update widgets - firewall state change will update
        }

        // Receive update from the service - update icon
        if (AppWidgetManager.ACTION_APPWIDGET_UPDATE.equals(intent.getAction())) {
            updateGUIAll(context, false);
        }
    }

    // Loop through all Widgets of this class - updating
    private void updateGUIAll(Context context, boolean starting)
    {
        int[] ids = AppWidgetManager.getInstance(context).getAppWidgetIds(
                new ComponentName(context, Widget1Provider.class));
        Logs.myLog("Widget1 - updateGUIAll() - Number of Widgets = " + ids.length,4);
        for (int id : ids) {
            updateGUI(context, id, starting);
        }
    }

    void updateGUI(Context context, int appWidgetId, boolean starting)
    {
        Logs.myLog("Widget1 - updateGUI() - Widget ID = " + appWidgetId,4);

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget1_layout);

        boolean on = Global.getFirewallState();
        views.setImageViewResource(R.id.widgit1_switch,
                on ? R.drawable.switch_on : starting ? R.drawable.switch_wait : R.drawable.switch_off);
        views.setViewVisibility(R.id.widgit1_disabled, on || starting ? View.INVISIBLE : View.VISIBLE);
        views.setViewVisibility(R.id.widgit1_wall, on || starting ? View.VISIBLE : View.INVISIBLE);

        // Attach an on-click listener to the button
        Intent intent = new Intent(context, Widget1Provider.class);
        intent.setAction(Global.TOGGLE);
        intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
        PendingIntent pendingIntent = PendingIntentCompat.getBroadcast(context, appWidgetId, intent, 0, false);
        views.setOnClickPendingIntent(R.id.widgit1_switch, pendingIntent);

        // Tell the AppWidgetManager to perform an update on the current app widget
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, views);
    }
}
