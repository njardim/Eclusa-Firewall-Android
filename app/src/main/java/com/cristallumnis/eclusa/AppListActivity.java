package com.cristallumnis.eclusa;

import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.view.MenuItem;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** A screen with the list of apps: the main one, and the one where the user chooses the app of a widget. */
abstract class AppListActivity extends BaseActivity {

    AppInfoAdapter adapter;
    boolean systemApps = false; // or the ones of the user
    private boolean sortAgain = false; // after the next scan
    private Dialog progress = null;

    private static final String SYSTEM_APPS = "systemApps"; // when Android starts this screen again

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Global.REBUILD_APPS_DONE.equals(intent.getAction())) {
                closeProgress();
                appsChanged();
            } else {
                firewallChanged();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Only if the user opened us before Android told us that the phone has started
        ServiceFW.attend(this);

        setContentView(R.layout.activity_apps);
        ((TextView) findViewById(R.id.activity_main_title)).setText(title());
        adapter = new AppInfoAdapter(this, this::tapped);
        ((ListView) findViewById(R.id.listViewApps)).setAdapter(adapter);
        findViewById(R.id.activity_main_menu_icon).setOnClickListener(icon -> {
            closeSearch();
            PopupMenu popup = new PopupMenu(this, icon);
            popup.inflate(menu());
            popup.getMenu().findItem(R.id.action_apps_system).setTitle(
                    systemApps ? R.string.activity_main_menu_apps_user : R.string.activity_main_menu_apps_system);
            prepareMenu(popup);
            popup.setOnMenuItemClickListener(this::menuTapped);
            popup.show();
        });
        setUpSearch(R.id.activity_main_filter_icon);

        if (savedInstanceState != null) {
            systemApps = savedInstanceState.getBoolean(SYSTEM_APPS);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean(SYSTEM_APPS, systemApps);
    }

    abstract int title();

    abstract int menu();

    abstract void tapped(AppInfo app);

    void prepareMenu(PopupMenu popup) {
    }

    boolean menuTapped(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_apps_system) {
            systemApps = !systemApps;
            showApps();
        } else if (id == R.id.action_refresh) {
            sortAgain = true;
            showProgress();
            Global.getAppListBackground();
        }
        return true;
    }

    void firewallChanged() {
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(Global.REBUILD_APPS_DONE);
        filter.addAction(Global.FIREWALL_STATE_CHANGE);
        Global.registerInternal(this, receiver, filter);

        if (Global.appListFW.isEmpty()) {
            showProgress();
        } else {
            appsChanged();
        }
        firewallChanged();
        Global.getAppListBackground(); // does nothing if a scan is on its way already
    }

    @Override
    protected void onPause() {
        unregisterReceiver(receiver);
        closeProgress(); // onResume() shows it again if we still need it
        super.onPause();
    }

    private void showProgress() {
        closeProgress();
        progress = new AppListDialog(this);
        progress.show();
    }

    private void closeProgress() {
        if (progress != null) {
            progress.dismiss();
            progress = null;
        }
    }

    // After a scan. Most find the same apps, and then the list must not move unless the user wants that
    void appsChanged() {
        if (sortAgain) {
            sortAgain = false;
            showApps();
        } else {
            adapter.update(apps(), order());
        }
    }

    // The user wants to see other apps, or another order
    void showApps() {
        adapter.setApps(apps(), order());
        ((ListView) findViewById(R.id.listViewApps)).setSelection(0);
    }

    // The one that the user wants: see AppInfo.sort()
    static int order() {
        return Global.prefs().getInt("settingsSortOption", AppInfo.SORT_NAME);
    }

    // The ones that this screen is about
    List<AppInfo> apps() {
        List<AppInfo> apps = new ArrayList<>();
        for (AppInfo app : Global.appListFW.values()) {
            if (app.system == systemApps) {
                apps.add(app);
            }
        }
        return apps;
    }

    @Override
    void search(String text) {
        adapter.search(text);
    }
}
