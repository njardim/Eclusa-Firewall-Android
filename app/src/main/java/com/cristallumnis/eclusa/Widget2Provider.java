// Changed from the original version: see README.md
package com.cristallumnis.eclusa;

import androidx.core.app.PendingIntentCompat;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.RemoteViews;

import static com.cristallumnis.eclusa.Global.getContext;

public class Widget2Provider extends AppWidgetProvider {
    

    public void updateGUIAll(Context context)
    {
        Logs.myLog("Widget2 - updateGUIAll()", 4);

        // Update all the widgets - we need to do this in case two
        // widgets have the same app on them
        // Loop through all Widgets of this class - updating
        AppWidgetManager man = AppWidgetManager.getInstance(context);
        int[] ids = man.getAppWidgetIds(
                new ComponentName(context, Widget2Provider.class));
        Logs.myLog("Widget2 - updateGUIAll() - Number of Widgets = " + ids.length,4);

        for (int i = 0; i < ids.length; i++) {
            Logs.myLog("Widget2 - updateGUIAll () - Updating Widget: " + ids[i],4);

            updateGUI(context, ids[i]);
        }
    }

    public void updateGUI(Context context, int appWidgetId)
    {
        Logs.myLog("Widget2 - updateGUI() - Widget ID = " + appWidgetId,4);

        AppWidgetManager manager = AppWidgetManager.getInstance(context);

        // Test what happens if we delete an app and widget stil left
        int uid = Rules.getWidget(appWidgetId);

        // Gets info on itself somehow!
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget2_layout);

        if (Global.getFirewallState() == true) {
            views.setViewVisibility(R.id.widgit2_wall, View.VISIBLE);
            views.setViewVisibility(R.id.widgit2_disabled, View.INVISIBLE);
        } else {
            views.setViewVisibility(R.id.widgit2_disabled, View.VISIBLE);
            views.setViewVisibility(R.id.widgit2_wall, View.INVISIBLE);
        }

        // -1 if we have no record of the widget, or its app has been deleted
        int state = (uid == Rules.NONE) ? Rules.NONE : Rules.get(uid);

        if (state == Rules.NONE)
        {
            Logs.myLog("Widget2 - updateGUI() - No app: " + uid,4);

            views.setImageViewBitmap(R.id.widgit2_icon, Global.drawableToBitmap(getContext().getResources().getDrawable(R.drawable.ic_alert)));
            views.setViewVisibility(R.id.widgit2_deny, View.INVISIBLE);
            views.setViewVisibility(R.id.widgit2_allow, View.INVISIBLE);
            // maybe we should delete the widget?
            // This may remove the pressable intent
            manager.updateAppWidget(appWidgetId, views);
            return;
        }

        // May not have icon in App list yet list
        views.setImageViewBitmap(R.id.widgit2_icon, Global.drawableToBitmap(getIcon2(uid)));

        if (state >= Rules.BLOCKED) {
            views.setViewVisibility(R.id.widgit2_deny, View.VISIBLE);
            views.setViewVisibility(R.id.widgit2_allow, View.INVISIBLE);
        } else {
            views.setViewVisibility(R.id.widgit2_allow, View.VISIBLE);
            views.setViewVisibility(R.id.widgit2_deny, View.INVISIBLE);
        }

        // Create an Intent to launch Activity
        Intent intent = new Intent(context, Widget2Provider.class);
        intent.setAction(Global.TOGGLEAPP);
        intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
        PendingIntent pendingIntent = PendingIntentCompat.getBroadcast(context, appWidgetId, intent, 0, false);

        // Attach an on-click listener to the button
        views.setOnClickPendingIntent(R.id.widgit2_icon, pendingIntent);


        // Tell the AppWidgetManager to perform an update on the current app widget
        manager.updateAppWidget(appWidgetId, views);

    }



    @Override
    public void onReceive(Context context, Intent intent)
    {
        super.onReceive(context, intent);

        Logs.myLog("Widget2 - onReceive() - Action = " + intent.getAction(),4);

        // Receive update from the service - update icon - may just set to not firewalled...
        if (AppWidgetManager.ACTION_APPWIDGET_UPDATE.equals(intent.getAction()))
        {
            updateGUIAll(context);
        }

        // These come direct from Intents, not Broadcasts
        if (Global.TOGGLEAPP.equals(intent.getAction())) {
            int uid = Rules.getWidget(intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID));

            if ((uid != Rules.NONE) && (Rules.get(uid) != Rules.NONE)) {
                Global.toggleApp(uid); // updates the widgets too
            } else {
                updateGUIAll(context); // the app is gone
            }
        }
    }


    private Drawable getIcon2(int uid)
    {

        if (Global.appListFW != null) {
            AppInfo app = Global.appListFW.get(uid);
            if ((app != null) && (app.icon != null)) {
                return app.icon;
            }
        }

        Drawable icon;

        PackageManager pm = Global.getContext().getPackageManager();
        String packageName = pm.getNameForUid(uid);

        // Huh claims Firefox packageName is: org.mozilla.firefox.sharedID
        // But I cannot find any other app that shares the same UID
        // So this is not great

        PackageManager pManager = Global.getContext().getPackageManager();

        try {
            icon = pManager.getApplicationIcon(packageName);
        } catch (Exception e) {
            icon = getContext().getResources().getDrawable(R.drawable.ic_apps);
            Logs.myLog("Widget2 - onReceive() - Cannot get icon for : " + packageName + " - UID: " + uid,4);
        }

        return icon;

    }
}
