// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ListView;
import android.widget.PopupMenu;

public class ActivityLogs extends BaseActivity {

    private static final int[] LEVELS = {R.id.action_log_0, R.id.action_log_1, R.id.action_log_2,
            R.id.action_log_3, R.id.action_log_4};

    private LogAdapter adapter;
    private String search = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_logs);
        adapter = new LogAdapter(this);
        ((ListView) findViewById(R.id.activity_logs_listview)).setAdapter(adapter);
        findViewById(R.id.activity_logs_menu_icon).setOnClickListener(this::showMenu);
        setUpSearch(R.id.activity_logs_search_icon);
    }

    @Override
    protected void onResume() {
        super.onResume();
        showLogs();
    }

    private void showLogs() {
        findViewById(R.id.activity_logs_off).setVisibility(Global.settingsLogLevel == 0 ? View.VISIBLE : View.GONE);
        ListView list = findViewById(R.id.activity_logs_listview);
        adapter.getFilter().filter(search, count -> list.setSelection(count - 1)); // the last thing that happened
    }

    @Override
    void search(String text) {
        search = text;
        adapter.getFilter().filter(search);
    }

    private void showMenu(View icon) {
        PopupMenu popup = new PopupMenu(this, icon);
        popup.inflate(R.menu.menu_logs);
        Menu menu = popup.getMenu();
        menu.findItem(R.id.action_logging_level).getSubMenu().setHeaderTitle(R.string.log_level);
        menu.findItem(R.id.action_logcat).setChecked(Global.settingsEnableLogcat);
        menu.findItem(LEVELS[Global.settingsLogLevel]).setChecked(true);
        popup.setOnMenuItemClickListener(this::menuTapped);
        popup.show();
    }

    private boolean menuTapped(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_logging_level) {
            return false; // opens the levels
        } else if (id == R.id.action_logcat) {
            Logs.setLogcat(!Global.settingsEnableLogcat);
        } else if (id == R.id.action_share) {
            Logs.share();
        } else {
            if (id == R.id.action_clear) {
                Logs.clear();
            }
            for (int level = 0; level < LEVELS.length; level++) {
                if (id == LEVELS[level]) {
                    Logs.setLevel(level);
                }
            }
            showLogs(); // also the item to refresh them
        }
        return true;
    }
}
