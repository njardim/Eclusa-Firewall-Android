// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.drawable.Icon;
import android.widget.RemoteViews;

/** Blocks and allows one app, that the user chooses in Widget2Configure. */
public class Widget2Provider extends StateWidget {

    @Override
    public void onDeleted(Context context, int[] ids) {
        for (int id : ids) {
            Rules.removeWidget(id);
        }
    }

    @Override
    public void onRestored(Context context, int[] oldIds, int[] newIds) {
        Rules.renumberWidgets(oldIds, newIds);
        super.onRestored(context, oldIds, newIds);
    }

    // The shield is in color if the app can use the Internet, and gray if it is blocked. While the
    // firewall is off, all of it is gray
    @Override
    RemoteViews draw(Context context, int id) {
        boolean on = Global.getFirewallState();
        Intent question = new Intent(context, ActivityConfirm.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        int fw = Rules.get(Rules.getWidget(id));
        if (fw == Rules.NONE) { // the app is gone, or this widget came from another phone
            String name = context.getString(R.string.select_app);
            return draw(context, id, getIcon(context, "", on), 0, name, name, question);
        }
        boolean blocked = Rules.isBlocked(fw);
        String packageName = Rules.getWidgetPackage(id);
        CharSequence name = getLabel(context, packageName);
        int state = !on ? R.string.notify_firewall_off : blocked ? R.string.state_blocked : R.string.state_allowed;
        return draw(context, id, getIcon(context, packageName, on),
                on && !blocked ? R.drawable.widget_shield_on : R.drawable.widget_shield_off,
                name, name + ": " + context.getString(state), question);
    }

    // In gray it only has the colors of our own gray icon, or a black and white one would look the same
    private static Icon getIcon(Context context, String packageName, boolean color) {
        Bitmap icon = Global.getIcon(packageName);
        if (color) {
            return Icon.createWithBitmap(icon);
        }
        int dark = context.getColor(R.color.off_dark);
        int light = context.getColor(R.color.off_light);
        ColorMatrix gray = new ColorMatrix();
        gray.setSaturation(0);
        gray.postConcat(new ColorMatrix(new float[]{
                (Color.red(light) - Color.red(dark)) / 255f, 0, 0, 0, Color.red(dark),
                0, (Color.green(light) - Color.green(dark)) / 255f, 0, 0, Color.green(dark),
                0, 0, (Color.blue(light) - Color.blue(dark)) / 255f, 0, Color.blue(dark),
                0, 0, 0, 1, 0}));

        Paint paint = new Paint();
        paint.setColorFilter(new ColorMatrixColorFilter(gray));
        Bitmap result = Bitmap.createBitmap(icon.getWidth(), icon.getHeight(), Bitmap.Config.ARGB_8888);
        new Canvas(result).drawBitmap(icon, 0, 0, paint);
        return Icon.createWithBitmap(result);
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
