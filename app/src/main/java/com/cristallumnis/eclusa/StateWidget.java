package com.cristallumnis.eclusa;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.widget.RemoteViews;

/** What our widgets have in common: an icon that says ON or OFF, and a tap on it asks before that changes. */
abstract class StateWidget extends AppWidgetProvider {

    static final int ON = R.drawable.widget_state_on;
    static final int OFF = R.drawable.widget_state_off;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (AppWidgetManager.ACTION_APPWIDGET_UPDATE.equals(intent.getAction())) {
            // All of them. Only Android says which: see Global.updateMyWidgets()
            for (int id : AppWidgetManager.getInstance(context).getAppWidgetIds(
                    new ComponentName(context, getClass()))) {
                update(context, id);
            }
        } else {
            super.onReceive(context, intent);
        }
    }

    abstract void update(Context context, int id);

    // The state is one of the images above, or 0 for none. The question is for ActivityConfirm
    static void show(Context context, int id, Icon icon, int state, String description, Intent question) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget);
        views.setImageViewIcon(R.id.widget_icon, icon);
        views.setImageViewResource(R.id.widget_state, state);
        views.setContentDescription(R.id.widget_icon, description);
        views.setOnClickPendingIntent(R.id.widget_icon,
                PendingIntent.getActivity(context, id, question, PendingIntent.FLAG_IMMUTABLE));
        AppWidgetManager.getInstance(context).updateAppWidget(id, views);
    }
}
