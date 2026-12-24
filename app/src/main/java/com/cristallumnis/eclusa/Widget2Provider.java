// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.widget.RemoteViews;

/** Blocks and allows one app, that the user chooses in Widget2Configure. */
public class Widget2Provider extends AppWidgetProvider {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (Global.TOGGLEAPP.equals(intent.getAction())) {
            int uid = Rules.getWidget(intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID));
            int fw = Rules.get(uid);
            if ((fw != Rules.NONE) && !asksFirst(uid, fw)) {
                Global.toggleApp(uid); // updates the widgets too
            } else {
                updateAll(context); // the app is gone, or the widget has yet to show that it is allowed
            }
        } else if (AppWidgetManager.ACTION_APPWIDGET_UPDATE.equals(intent.getAction())) {
            updateAll(context);
        } else {
            super.onReceive(context, intent);
        }
    }

    @Override
    public void onDeleted(Context context, int[] ids) {
        for (int id : ids) {
            Rules.removeWidget(id);
        }
    }

    // More than one can have the same app
    private static void updateAll(Context context) {
        for (int id : AppWidgetManager.getInstance(context).getAppWidgetIds(
                new ComponentName(context, Widget2Provider.class))) {
            update(context, id);
        }
    }

    static void update(Context context, int id) {
        int uid = Rules.getWidget(id);
        int fw = Rules.get(uid);
        boolean blocked = Global.getFirewallState() && Rules.isBlocked(fw);
        String packageName = (fw == Rules.NONE) ? "" : Rules.getWidgetPackage(id);

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget2_layout);
        views.setImageViewBitmap(R.id.widget2_icon, Global.getIcon(packageName));
        views.setImageViewResource(R.id.widget2_badge, blocked ? R.drawable.badge_on : R.drawable.badge_off);
        views.setContentDescription(R.id.widget2_badge, getLabel(context, packageName) + ": "
                + context.getString(blocked ? R.string.state_blocked : R.string.state_allowed));
        views.setOnClickPendingIntent(R.id.widget2_badge, getAction(context, id, uid, fw));
        AppWidgetManager.getInstance(context).updateAppWidget(id, views);
    }

    // As in the list: see Global.toggleApp()
    private static boolean asksFirst(int uid, int fw) {
        return !Rules.isBlocked(fw) && Global.isPushService(uid);
    }

    private static PendingIntent getAction(Context context, int id, int uid, int fw) {
        if (fw == Rules.NONE) {
            // The app is gone, or this widget came from another phone: choose one again
            return PendingIntent.getActivity(context, id, new Intent(context, Widget2Configure.class)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id), PendingIntent.FLAG_IMMUTABLE);
        } else if (!Global.getFirewallState()) {
            return Global.openGUI(); // no app is blocked now, and a tap would only seem to change that
        } else if (asksFirst(uid, fw)) {
            return PendingIntent.getActivity(context, id, new Intent(context, ActivityMain.class)
                    .putExtra(ActivityMain.EXTRA_BLOCK_PUSH_SERVICE, true), PendingIntent.FLAG_IMMUTABLE);
        }
        return PendingIntent.getBroadcast(context, id, new Intent(context, Widget2Provider.class)
                .setAction(Global.TOGGLEAPP)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id), PendingIntent.FLAG_IMMUTABLE);
    }

    private static CharSequence getLabel(Context context, String packageName) {
        PackageManager packageManager = context.getPackageManager();
        try {
            ApplicationInfo info = packageManager.getApplicationInfo(packageName, 0);
            return packageManager.getApplicationLabel(info);
        } catch (PackageManager.NameNotFoundException e) {
            return context.getString(R.string.select_app);
        }
    }
}
