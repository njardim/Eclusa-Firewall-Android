package com.cristallumnis.eclusa;

import android.app.PendingIntent;
import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.TextAppearanceSpan;
import android.util.SizeF;
import android.widget.RemoteViews;

import java.util.Map;

/** What our widgets have in common: an icon with a name, like an app has. A tap on it asks before anything changes. */
abstract class StateWidget extends AppWidgetProvider {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (AppWidgetManager.ACTION_APPWIDGET_UPDATE.equals(intent.getAction())) {
            // All of them. Only Android says which: see Global.updateMyWidgets()
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            onUpdate(context, manager, manager.getAppWidgetIds(new ComponentName(context, getClass())));
        } else {
            super.onReceive(context, intent);
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) {
            update(context, id);
        }
    }

    // The widgets of a backup have new IDs now. Android calls onUpdate() next
    @Override
    public void onRestored(Context context, int[] oldIds, int[] newIds) {
        Bundle ready = new Bundle();
        ready.putBoolean(AppWidgetManager.OPTION_APPWIDGET_RESTORE_COMPLETED, true);
        for (int id : newIds) {
            AppWidgetManager.getInstance(context).updateAppWidgetOptions(id, ready);
        }
    }

    void update(Context context, int id) {
        AppWidgetManager.getInstance(context).updateAppWidget(id, draw(context, id));
    }

    abstract RemoteViews draw(Context context, int id);

    // The shield goes on the corner of the icon, or is 0 for none. The question is for ActivityConfirm
    static RemoteViews draw(Context context, int id, Icon icon, int shield, CharSequence name, String description,
                            Intent question) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget);
        views.setImageViewIcon(R.id.widget_icon, icon);
        views.setImageViewResource(R.id.widget_shield, shield);
        views.setTextViewText(R.id.widget_name, likeAnApp(context, name));
        views.setContentDescription(R.id.widget, description);
        views.setOnClickPendingIntent(R.id.widget,
                PendingIntent.getActivity(context, id, question, PendingIntent.FLAG_IMMUTABLE));

        // Two lines for the name, unless that leaves less than 48dp for the icon
        RemoteViews low = new RemoteViews(views);
        low.setInt(R.id.widget_name, "setLines", 1);
        float twoLines = 30 * context.getResources().getConfiguration().fontScale;
        return new RemoteViews(Map.of(new SizeF(0, 0), low, new SizeF(0, 48 + twoLines), views));
    }

    // As the home screen writes the names of apps: white, or dark if the wallpaper is light
    private static CharSequence likeAnApp(Context context, CharSequence name) {
        WallpaperColors wallpaper = WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
        boolean light = (wallpaper != null)
                && ((wallpaper.getColorHints() & WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0);
        SpannableString text = new SpannableString(name.toString());
        text.setSpan(new TextAppearanceSpan(context, light ? R.style.NameOnLight : R.style.NameOnDark),
                0, text.length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE);
        return text;
    }
}
