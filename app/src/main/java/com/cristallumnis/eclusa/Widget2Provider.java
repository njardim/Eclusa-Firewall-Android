// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Icon;

/** Blocks and allows one app, that the user chooses in Widget2Configure. */
public class Widget2Provider extends StateWidget {

    @Override
    public void onDeleted(Context context, int[] ids) {
        for (int id : ids) {
            Rules.removeWidget(id);
        }
    }

    // ON: the app can use the Internet, also because the firewall is off
    @Override
    void update(Context context, int id) {
        Intent question = new Intent(context, ActivityConfirm.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        int fw = Rules.get(Rules.getWidget(id));
        if (fw == Rules.NONE) { // the app is gone, or this widget came from another phone
            show(context, id, Icon.createWithBitmap(Global.getIcon("")), 0,
                    context.getString(R.string.select_app), question);
            return;
        }
        boolean on = !Global.getFirewallState() || !Rules.isBlocked(fw);
        String packageName = Rules.getWidgetPackage(id);
        show(context, id, Icon.createWithBitmap(Global.getIcon(packageName)), on ? ON : OFF,
                getLabel(context, packageName) + ": "
                        + context.getString(on ? R.string.state_allowed : R.string.state_blocked), question);
    }

    static CharSequence getLabel(Context context, String packageName) {
        PackageManager packageManager = context.getPackageManager();
        try {
            ApplicationInfo info = packageManager.getApplicationInfo(packageName, 0);
            return packageManager.getApplicationLabel(info);
        } catch (PackageManager.NameNotFoundException e) {
            return packageName; // it went just now
        }
    }
}
