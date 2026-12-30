package com.cristallumnis.eclusa;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.graphics.drawable.BitmapDrawable;
import android.net.VpnService;
import android.os.Bundle;

/** The user tapped on a widget. That is easy to do by accident, so ask: only a dialog, over the home screen. */
public class ActivityConfirm extends Activity {

    private AlertDialog dialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        boolean cameBack = ServiceFW.attend(this); // see AppListActivity

        AlertDialog.Builder question;
        if (getIntent().hasExtra(AppWidgetManager.EXTRA_APPWIDGET_ID)) {
            question = askAboutApp(getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0));
        } else if (cameBack) {
            question = null; // the widget said OFF, and the firewall came back when this tap started us
        } else {
            question = askAboutFirewall();
        }

        if (question == null) {
            finish();
        } else {
            dialog = question.setOnDismissListener(closed -> finish()).show();
        }
    }

    // The user left without an answer, and would find an old question later
    @Override
    protected void onStop() {
        super.onStop();
        if (dialog != null) {
            dialog.dismiss();
        }
    }

    // Returns null if there is nothing to ask here
    private AlertDialog.Builder askAboutFirewall() {
        if (!Global.getFirewallState() && (VpnService.prepare(this) != null)) {
            Global.setAskFirst(true); // Android has to ask too, and the main screen can handle that
            open(ActivityMain.class);
            return null;
        }
        return Global.askAboutFirewall(this, () -> ServiceFW.start(this, Global.FIREWALL_WIDGET));
    }

    // The same
    private AlertDialog.Builder askAboutApp(int widget) {
        int uid = Rules.getWidget(widget);
        int fw = Rules.get(uid);
        if (fw == Rules.NONE) {
            open(Widget2Configure.class); // it has no app, or that is gone: choose one
            return null;
        } else if (!Global.getFirewallState()) {
            open(ActivityMain.class); // no app is blocked now, and this would only seem to change that
            return null;
        }

        boolean blocked = Rules.isBlocked(fw);
        Runnable nothing = () -> { };
        if (!blocked && Global.isPushService(uid)) {
            return Global.askToBlockPushService(this, uid,
                    Widget2Provider.getLabel(this, AppInfo.PUSH_SERVICE), nothing);
        }
        String packageName = Rules.getWidgetPackage(widget);
        return Global.askAboutApp(this, uid, nothing)
                .setIcon(new BitmapDrawable(getResources(), Global.getIcon(packageName)))
                .setTitle(Widget2Provider.getLabel(this, packageName))
                .setMessage(blocked ? R.string.widget_allow : R.string.widget_block);
    }

    // With the ID of the widget of an app, for Widget2Configure
    private void open(Class<? extends Activity> screen) {
        startActivity(new Intent(this, screen).putExtras(getIntent()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
