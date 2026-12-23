// Changed from the original version: see README.md
package com.cristallumnis.eclusa;

import android.app.Dialog;
import android.appwidget.AppWidgetManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.PopupMenu;

import java.util.ArrayList;
import java.util.Iterator;

import static com.cristallumnis.eclusa.Global.APPLIST_DOING;
import static com.cristallumnis.eclusa.Global.getContext;

public class Widget2Configure extends BaseActivity implements ActivityMainListener {

    private AppInfoAdapterWidget appListWidgetAdapter;
    private ArrayList<AppInfo> appListWidget;
    private ListView appListWidgetListView;
    private Context myContext;

    private int appWidgetId;

    private Dialog appLoadWidget = null;

    private BroadcastListener mReceiver;

    // When dialog starts show user apps
    private Boolean enableExpert = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        myContext = this;

        Global.getSettings();
        Logs.getLoggingLevel(); // gets level + housekeeping

        Logs.myLog("Widget2Configure - onCreate()", 2);

        Intent intent = getIntent();
        Bundle extras = intent.getExtras();
        if (extras != null) {
            appWidgetId = extras.getInt(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID);
        }


        setContentView(R.layout.widget2_configure);

        // Until we have the apps: the user can search already
        appListWidgetAdapter = new AppInfoAdapterWidget(myContext, new ArrayList<AppInfo>());

        ImageView btn = (ImageView) findViewById(R.id.activity_main_menu_icon);
        btn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showOptionsMenu(v);
            }
        });

        // When dialog starts show user apps
        enableExpert = false;

        setUpSearch(R.id.activity_main_filter_text, R.id.activity_main_filter_icon);
    }

    @Override
    void search(String text)
    {
        appListWidgetAdapter.getFilter().filter(text);
    }

    @Override
    protected void onPause() {
        Logs.myLog("Widget2Configure - onPause()", 2);

        if(mReceiver != null) {
            unregisterReceiver(mReceiver);
            mReceiver = null;
        }
        closeAppDialog(); // onResume() shows it again if we still need it
        super.onPause();
    }

    public void updateAppListWidgetListView()
    {
        Logs.myLog("Widget2Configure - updateAppListWidgetListView()", 2);

        // rebuild the app list
        Iterator<Integer> it = Global.appListFW.keySet().iterator();
        appListWidget = new ArrayList<AppInfo>();

        while (it.hasNext())
        {
            int key = it.next();
            AppInfo thisApp = Global.appListFW.get(key);
            if (thisApp.system == enableExpert) {
                appListWidget.add(thisApp);
                // Log.w("FWWidget2", "Add GUI app: " + thisApp.name);
            }
        }


        AppInfo.sort(appListWidget, AppInfo.SORT_NAME);

        appListWidgetAdapter = new AppInfoAdapterWidget(myContext, appListWidget);
        appListWidgetAdapter.updateFull();

        appListWidgetListView = (ListView) findViewById(R.id.listViewApps);
        appListWidgetListView.setAdapter(appListWidgetAdapter);

    }


    public void changeSelectedItem(int pos)
    {
        AppInfo thisApp = appListWidgetAdapter.getItem(pos);

        Rules.setWidget(appWidgetId, thisApp.UID2);
        new Widget2Provider().updateGUI(myContext, appWidgetId);

        Intent resultValue = new Intent();
        resultValue.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
        setResult(RESULT_OK, resultValue);

        appListWidgetAdapter.clearExpanded();

        finish();

    }


    void displayAppDialog()
    {
        // Display a loading dialog box until the app list is prepared by the service.
        closeAppDialog();
        appLoadWidget = new AppListDialog(myContext);
        appLoadWidget.show();
    }

    private void closeAppDialog()
    {
        if (appLoadWidget != null) {
            Logs.myLog("Close dialog", 3);
            appLoadWidget.dismiss();
            appLoadWidget = null;
        }
    }

    private class BroadcastListener extends BroadcastReceiver {
        public void onReceive(Context context, Intent intent) {
            // Logs.myLog("Widget2Configure - onReceive()", 2);

            if (Global.REBUILD_APPS_DONE.equals(intent.getAction()))
            {
                Logs.myLog("Widget2Configure - Process Global.REBUILD_APPS_DONE", 2);
                if (Global.appListFW != null)
                {
                    // close the dialog box if we had one open
                    closeAppDialog();

                    Global.updateMyWidgets();

                    updateAppListWidgetListView();

                }
            }

        }
    };


    @Override
    protected void onResume() {
        super.onResume();

        Logs.myLog("Widget2Configure - onResume()", 2);

        // register receiver
        mReceiver = new Widget2Configure.BroadcastListener();
        IntentFilter mIntentFilter = new IntentFilter();
        mIntentFilter.addAction(Global.FIREWALL_STATE_CHANGE);

        mIntentFilter.addAction(Global.REBUILD_APPS_DONE);

        Global.registerInternal(this, mReceiver, mIntentFilter);

        // If we have no list try and build one
        // Don't want widget refreshing really

        if (Global.appListState == APPLIST_DOING)
        {
            displayAppDialog();
        } else {
            if ( (Global.appListFW == null) || (Global.appListFW.isEmpty()) )
            {
                Logs.myLog("Widget2Configure - appListFW = null, so need to build", 2);
                displayAppDialog();
                Logs.myLog("Widget2Configure -> onResume -> Global.getAppListBackground()", 2);
                Global.getAppListBackground();
            } else {
                // we have a list so display it
                updateAppListWidgetListView();
            }
        }


    }


    public void showOptionsMenu(View v) {
        PopupMenu popup = new PopupMenu(this, v);
        popup.inflate(R.menu.menu_widget);
        // getMenuInflater().inflate(R.menu.menu_main, menu);

        closeSearch();

        Menu m = popup.getMenu();
        MenuItem item = m.findItem(R.id.action_apps_system);


        if (enableExpert == true) {
            item.setTitle(R.string.activity_main_menu_apps_user);
        } else {
            item.setTitle(R.string.activity_main_menu_apps_system);
        }


        // popup.getMenu().findItem(R.id.menu_name).setTitle(text);
        invalidateOptionsMenu();


        popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {


            @Override
            public boolean onMenuItemClick(MenuItem item) {
                int id = item.getItemId();
                if (id == R.id.action_logs) {
                    Intent intent = new Intent(myContext, ActivityLogs.class);
                    startActivity(intent);
                    return true;
                } else if (id == R.id.action_apps_system) {
                    if (enableExpert == true) {
                        enableExpert = false;
                    } else {
                        enableExpert = true;
                    }
                    Global.saveSetings();
                    updateAppListWidgetListView();
                    return true;
                } else if (id == R.id.action_refresh) {
                    Logs.myLog("Widget2Configure -> GUI Force Refresh -> Global.getAppListBackground()", 2);
                    Global.getAppListBackground();
                    displayAppDialog();
                    return true;
                } else {
                    return false;
                }
            }

        });

        popup.show();

    }

}
