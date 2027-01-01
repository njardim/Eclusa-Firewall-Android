// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import java.util.Arrays;

/** Android shows this when the user adds a widget for an app, to choose the app. */
public class Widget2Configure extends AppListActivity {

    private int widgetId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        findViewById(R.id.activity_main_firewall_icon).setVisibility(View.GONE);
        findViewById(R.id.activity_main_apps_header).setVisibility(View.GONE);

        widgetId = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        // If the user goes back without an app, Android does not add the widget
        setResult(RESULT_CANCELED, result());
        if (!isOurs()) {
            finish();
        }
    }

    // Any app can open this screen, with any number
    private boolean isOurs() {
        int[] ours = AppWidgetManager.getInstance(this).getAppWidgetIds(new ComponentName(this, Widget2Provider.class));
        return Arrays.stream(ours).anyMatch(id -> id == widgetId);
    }

    private Intent result() {
        return new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
    }

    @Override
    int title() {
        return R.string.select_app;
    }

    @Override
    int menu() {
        return R.menu.menu_widget;
    }

    @Override
    void tapped(AppInfo app) {
        Rules.setWidget(widgetId, app.uid);
        new Widget2Provider().update(this, widgetId);
        setResult(RESULT_OK, result());
        finish();
    }
}
