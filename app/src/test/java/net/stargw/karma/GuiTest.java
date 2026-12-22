package net.stargw.karma;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Intent;
import android.view.View;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.ProgressBar;

import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowAppWidgetManager;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.util.List;
import java.util.concurrent.TimeUnit;

/** A crash in the GUI takes the firewall down with it. */
public class GuiTest extends FirewallTestCase {

    private static final int ALPHA = 10300;
    private static final int BETA = 10301;

    private void type(Activity activity, String text) {
        ((EditText) activity.findViewById(R.id.activity_main_filter_text)).setText(text);
    }

    private void searchWithoutAppList(Class<? extends Activity> screen) {
        Global.appListState = Global.APPLIST_DOING;
        Activity activity = Robolectric.buildActivity(screen).setup().get();
        View search = activity.findViewById(R.id.activity_main_filter_icon);

        search.performClick();
        type(activity, "a");
        search.performClick(); // closes it

        search.performClick();
        type(activity, "b");
        activity.onBackPressed(); // closes it too
        ShadowLooper.idleMainLooper();
        Global.appListState = Global.APPLIST_DONE;
    }

    @Test
    public void searchDoesNotCrashWithoutAppList() {
        searchWithoutAppList(ActivityMain.class);
    }

    @Test
    public void widgetSearchDoesNotCrashWithoutAppList() {
        searchWithoutAppList(Widget2Configure.class);
    }

    @Test
    public void widgetDoesNotCrashWithoutAppIcon() {
        install("alpha.app", ALPHA, "Alpha");
        Global.getAppList();
        addWidget(11);
        configureWidget(11, ALPHA);

        Global.appListFW.get(ALPHA).icon = null;
        new Widget2Provider().updateGUIAll(app);
    }

    private ShadowAppWidgetManager widgets() {
        return Shadow.extract(AppWidgetManager.getInstance(app));
    }

    private void addWidget(int id) {
        AppWidgetProviderInfo info = new AppWidgetProviderInfo();
        info.provider = new ComponentName(app, Widget2Provider.class);
        info.initialLayout = R.layout.widget2_layout;
        widgets().addBoundWidget(id, info);
    }

    private void configureWidget(int id, int uid) {
        Intent intent = new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        Widget2Configure screen = Robolectric.buildActivity(Widget2Configure.class, intent).setup().get();
        ListView list = screen.findViewById(R.id.listViewApps);
        for (int i = 0; i < list.getCount(); i++) {
            if (((AppInfo) list.getItemAtPosition(i)).UID2 == uid) {
                screen.changeSelectedItem(i);
                return;
            }
        }
        throw new AssertionError("Not in the list: " + uid);
    }

    @Test
    public void eachWidgetBlocksItsOwnApp() {
        install("alpha.app", ALPHA, "Alpha");
        install("beta.app", BETA, "Beta");
        Global.getAppList();
        addWidget(11);
        addWidget(22);
        configureWidget(11, ALPHA);
        configureWidget(22, BETA);

        widgets().getViewFor(22).findViewById(R.id.widgit2_icon).performClick();
        ShadowLooper.idleMainLooper();

        assertTrue("Alpha", Rules.get(ALPHA) < Rules.BLOCKED);
        assertTrue("Beta", Rules.get(BETA) >= Rules.BLOCKED);
    }

    @Test
    public void scanDoesNotSendABroadcastPerApp() {
        for (int i = 0; i < 100; i++) {
            install("app" + i, 11000 + i, "App " + i);
        }
        List<Intent> broadcasts = ((ShadowApplication) Shadow.extract(app)).getBroadcastIntents();
        int before = broadcasts.size();

        Global.getAppList();

        int sent = ((ShadowApplication) Shadow.extract(app)).getBroadcastIntents().size() - before;
        assertTrue("sent " + sent, sent < 5);
    }

    private void showsScanProgress(Class<? extends Activity> screen) {
        Global.appListState = Global.APPLIST_DOING;
        ActivityController<? extends Activity> activity = Robolectric.buildActivity(screen).setup();
        Dialog hidden = ShadowDialog.getLatestDialog();
        activity.pause();
        assertFalse(hidden.isShowing());
        activity.resume();
        Dialog dialog = ShadowDialog.getLatestDialog();
        ProgressBar bar = dialog.findViewById(R.id.progBar);
        assertTrue(dialog.isShowing());

        Global.packageMax = 200;
        for (int done : new int[]{50, 150}) {
            Global.packageCurrent = done;
            ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
            assertEquals(done / 2, bar.getProgress());
        }

        Global.appListState = Global.APPLIST_DONE;
        app.sendBroadcast(new Intent(Global.REBUILD_APPS_DONE));
        ShadowLooper.idleMainLooper();
        assertFalse(dialog.isShowing());
    }

    @Test
    public void mainScreenShowsScanProgress() {
        showsScanProgress(ActivityMain.class);
    }

    @Test
    public void widgetScreenShowsScanProgress() {
        showsScanProgress(Widget2Configure.class);
    }
}
