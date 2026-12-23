package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Dialog;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.RectF;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.fakes.RoboMenuItem;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowAppWidgetManager;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowPopupMenu;
import org.robolectric.shadows.ShadowToast;
import org.robolectric.shadows.ShadowVpnService;
import org.robolectric.util.ReflectionHelpers;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** A crash in the GUI takes the firewall down with it. */
public class GuiTest extends FirewallTestCase {

    private static final int ALPHA = 10300;
    private static final int BETA = 10301;
    private static final int PUSH = 10302;
    private static final String PUSH_SERVICE = "com.google.android.gms";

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
        installAllowed("alpha.app", ALPHA);
        installAllowed("beta.app", BETA);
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

    private ActivityMain mainScreen() {
        Global.getAppList();
        return Robolectric.buildActivity(ActivityMain.class).setup().get();
    }

    private boolean tapMenu(ActivityMain screen, int menuItem) {
        screen.findViewById(R.id.activity_main_menu_icon).performClick();
        ShadowPopupMenu menu = Shadow.extract(ShadowPopupMenu.getLatestPopupMenu());
        return menu.getOnMenuItemClickListener().onMenuItemClick(new RoboMenuItem(menuItem));
    }

    private Dialog choose(ActivityMain screen, int menuItem) {
        tapMenu(screen, menuItem);
        return ShadowDialog.getLatestDialog();
    }

    private void tap(ActivityMain screen, int uid) {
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
    public void firstTapAllowsANewAppThatIsBlocked() {
        install("alpha.app", ALPHA, "Alpha");
        ActivityMain screen = mainScreen();
        assertEquals(40, Rules.get(ALPHA)); // new

        tap(screen, ALPHA);
        assertEquals(Rules.ALLOWED, Rules.get(ALPHA));
        assertEquals(Rules.ALLOWED, Global.appListFW.get(ALPHA).fw);

        tap(screen, ALPHA);
        assertEquals(Rules.BLOCKED, Rules.get(ALPHA));
        assertEquals(Rules.BLOCKED, Global.appListFW.get(ALPHA).fw);
    }

    @Test
    public void blockingEveryAppUpdatesTheWidgets() {
        installAllowed("alpha.app", ALPHA);
        addWidget(11);
        configureWidget(11, ALPHA);
        assertEquals(View.INVISIBLE, widgets().getViewFor(11).findViewById(R.id.widgit2_deny).getVisibility());

        // The firewall is off, so it does not do this for us
        choose(mainScreen(), R.id.action_apps_toggle).findViewById(R.id.blockButton).performClick();
        ShadowLooper.idleMainLooper();

        assertEquals(Rules.BLOCKED, Rules.get(ALPHA));
        assertEquals(View.VISIBLE, widgets().getViewFor(11).findViewById(R.id.widgit2_deny).getVisibility());
    }

    @Test
    public void theBadgeOfAWidgetIsOnItsTileInACellOfAnyShape() {
        for (int[] cell : new int[][]{{200, 200}, {200, 300}, {300, 200}}) {
            View widget = View.inflate(Global.getContext(), R.layout.widget2_layout, null);
            widget.measure(View.MeasureSpec.makeMeasureSpec(cell[0], View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(cell[1], View.MeasureSpec.EXACTLY));
            widget.layout(0, 0, cell[0], cell[1]);

            RectF tile = drawnAt(widget, R.id.widgit2_wall);
            for (int badge : new int[]{R.id.widgit2_allow, R.id.widgit2_deny}) {
                assertEquals(tile.right, drawnAt(widget, badge).right, 1);
                assertEquals(tile.bottom, drawnAt(widget, badge).bottom, 1);
            }
        }
    }

    /** Where the drawing of an image ends up in its widget */
    private static RectF drawnAt(View widget, int id) {
        ImageView image = widget.findViewById(id);
        RectF at = new RectF(image.getDrawable().getBounds());
        image.getImageMatrix().mapRect(at);
        at.offset(image.getLeft() + image.getPaddingLeft(), image.getTop() + image.getPaddingTop());
        return at;
    }

    /** Google Play services, that share their UID with others. All apps get their notifications through them. */
    private void installPushService(int flags) {
        install("a.google.framework", PUSH, "Framework");
        install(PUSH_SERVICE, PUSH, "Google Play services");
        install("z.google.other", PUSH, "Other");
        for (String packageName : new String[]{"a.google.framework", PUSH_SERVICE, "z.google.other"}) {
            packages().getInternalMutablePackageInfo(packageName).applicationInfo.flags |= flags;
        }
    }

    private ActivityMain systemApps() {
        ActivityMain screen = mainScreen();
        tapMenu(screen, R.id.action_apps_system);
        return screen;
    }

    private View row(ActivityMain screen, int uid) {
        ListView list = screen.findViewById(R.id.listViewApps);
        for (int i = 0; i < list.getCount(); i++) {
            if (((AppInfo) list.getItemAtPosition(i)).UID2 == uid) {
                return list.getAdapter().getView(i, null, list);
            }
        }
        throw new AssertionError("Not in the list: " + uid);
    }

    private String text(View view, int id) {
        return ((TextView) view.findViewById(id)).getText().toString();
    }

    @Test
    public void blockingEverySystemAppKeepsTheNotificationsOfAllowedApps() {
        installPushService(ApplicationInfo.FLAG_SYSTEM);
        install("system.app", BETA, "System");
        packages().getInternalMutablePackageInfo("system.app").applicationInfo.flags |= ApplicationInfo.FLAG_SYSTEM;
        ActivityMain screen = systemApps();
        tapYes(screen, PUSH, false); // it was new, so blocked
        assertEquals(Rules.ALLOWED, Rules.get(PUSH));

        Dialog dialog = choose(screen, R.id.action_apps_toggle);
        assertTrue(text(dialog.getWindow().getDecorView(), R.id.confirmMessageB).contains("Google Play services"));
        dialog.findViewById(R.id.blockButton).performClick();

        assertEquals(Rules.BLOCKED, Rules.get(BETA));
        assertEquals(Rules.ALLOWED, Rules.get(PUSH));
        assertFalse(Rules.blocked().contains(PUSH_SERVICE));
    }

    private void tapYes(ActivityMain screen, int uid, boolean asks) {
        Dialog before = ShadowDialog.getLatestDialog();
        tap(screen, uid);
        Dialog dialog = ShadowDialog.getLatestDialog();
        assertEquals(asks, dialog != before);
        if (asks) {
            dialog.findViewById(R.id.yesButton).performClick();
        }
    }

    // It stays the choice of the user
    @Test
    public void notificationsCanBeBlockedAfterAWarning() {
        installPushService(ApplicationInfo.FLAG_SYSTEM);
        ActivityMain screen = systemApps();
        tapYes(screen, PUSH, false);

        tap(screen, PUSH);
        ShadowDialog.getLatestDialog().findViewById(R.id.noButton).performClick();
        assertEquals(Rules.ALLOWED, Rules.get(PUSH));

        tapYes(screen, PUSH, true);
        assertEquals(Rules.BLOCKED, Rules.get(PUSH));

        choose(screen, R.id.action_apps_toggle).findViewById(R.id.blockButton).performClick();
        assertEquals(Rules.BLOCKED, Rules.get(PUSH));
    }

    // Not as "_Apps (UID 10302)", where nobody would look for it
    @Test
    public void theListSaysWhereNotificationsComeFrom() {
        installPushService(ApplicationInfo.FLAG_SYSTEM);

        View row = row(systemApps(), PUSH);

        assertEquals("Google Play services", text(row, R.id.activity_main_row_app_name));
        assertEquals(app.getString(R.string.push_service_blocked), text(row, R.id.activity_main_row_app_traffic));
    }

    // Any app can call itself that on a phone without Google
    @Test
    public void onlyThePushServiceOfThePhoneIsSpecial() {
        installPushService(0);
        ActivityMain screen = mainScreen();
        tapYes(screen, PUSH, false);
        assertEquals(Rules.ALLOWED, Rules.get(PUSH));

        choose(screen, R.id.action_apps_toggle).findViewById(R.id.blockButton).performClick();

        assertEquals(Rules.BLOCKED, Rules.get(PUSH));
    }

    private void opensSearchWithoutLeaks(Class<? extends Activity> screen, int icon, int field) {
        Activity activity = Robolectric.buildActivity(screen).setup().get();
        EditText text = activity.findViewById(field);
        int before = listeners(text);
        for (int i = 0; i < 3; i++) {
            activity.findViewById(icon).performClick();
            assertEquals(View.VISIBLE, text.getVisibility());
            activity.findViewById(icon).performClick();
            assertEquals(View.GONE, text.getVisibility());
        }
        assertEquals(before, listeners(text));
    }

    private int listeners(EditText text) {
        Collection<?> listeners = ReflectionHelpers.getField(text, "mListeners");
        return listeners == null ? 0 : listeners.size();
    }

    @Test
    public void searchDoesNotAddAListenerEachTime() {
        opensSearchWithoutLeaks(ActivityMain.class, R.id.activity_main_filter_icon, R.id.activity_main_filter_text);
        opensSearchWithoutLeaks(Widget2Configure.class, R.id.activity_main_filter_icon, R.id.activity_main_filter_text);
        opensSearchWithoutLeaks(ActivityLogs.class, R.id.activity_logs_search_icon, R.id.activity_logs_filter_text);
    }

    @Test
    public void searchFindsApps() {
        installAllowed("alpha.app", ALPHA);
        installAllowed("beta.app", BETA);
        ActivityMain screen = mainScreen();
        ListView list = screen.findViewById(R.id.listViewApps);
        screen.findViewById(R.id.activity_main_filter_icon).performClick();

        type(screen, "beta");
        ShadowLooper.idleMainLooper();
        assertEquals(1, list.getCount());
        assertEquals(BETA, ((AppInfo) list.getItemAtPosition(0)).UID2);

        screen.onBackPressed(); // closes the search
        ShadowLooper.idleMainLooper();
        assertEquals(2, list.getCount());
        assertFalse(screen.isFinishing());
        screen.onBackPressed();
        assertTrue(screen.isFinishing());
    }

    private Dialog enterSubnet(String... parts) {
        Dialog dialog = choose(mainScreen(), R.id.action_subnet);
        int[] fields = {R.id.subnet1, R.id.subnet2, R.id.subnet3, R.id.subnet4, R.id.subnetMask};
        for (int i = 0; i < fields.length; i++) {
            ((EditText) dialog.findViewById(fields[i])).setText(parts[i]);
        }
        dialog.findViewById(R.id.subnetAllowButton).performClick();
        return dialog;
    }

    /** 10.0.0.0/24 must not become 24/0.0.0.10, although everything else is the other way round in Arabic. */
    @Test
    @Config(qualifiers = "ar-ldrtl-w360dp-h640dp")
    public void addressesReadFromLeftToRight() {
        View dialog = choose(mainScreen(), R.id.action_subnet).getWindow().getDecorView();
        ShadowLooper.idleMainLooper(); // draws it
        assertEquals(View.LAYOUT_DIRECTION_RTL, dialog.getLayoutDirection());
        int before = 0;
        for (int id : new int[]{R.id.subnet1, R.id.subnet2, R.id.subnet3, R.id.subnet4, R.id.subnetMask}) {
            int left = dialog.findViewById(id).getLeft();
            assertTrue(left + " after " + before, left > before);
            before = left;
        }
    }

    /** Android cuts a title after one line, and many languages need two. */
    @Test
    public void longTitlesAreNotCut() {
        Dialog dialog = choose(mainScreen(), R.id.action_apps_toggle);
        assertTrue(((TextView) dialog.findViewById(android.R.id.title)).getMaxLines() > 1);
    }

    @Test
    public void subnetHasToBeComplete() {
        for (String[] wrong : new String[][]{
                {"192", "168", "1", "0", ""}, {"192", "168", "1", "0", "0"}, {"192", "168", "1", "0", "33"},
                {"192", "168", "", "0", "24"}, {"192", "168", "256", "0", "24"}}) {
            assertTrue(String.join(".", wrong), enterSubnet(wrong).isShowing());
            assertEquals("", prefs.getString("settingsSubnet", ""));
        }

        assertFalse(enterSubnet("192", "168", "001", "0", "24").isShowing());
        assertEquals("192.168.1.0/24", prefs.getString("settingsSubnet", "")); // Java cannot parse 001
    }

    // The folder of a translation has to have the code of the language, not of the country
    @Test
    @Config(qualifiers = "uk-rUA")
    public void speaksUkrainian() {
        assertEquals("Додатки",
                app.getString(R.string.activity_main_menu_title));
    }

    // Other apps can read what we send to the browser, and so can the site
    @Test
    public void helpSaysNothingAboutTheUser() {
        ActivityMain screen = mainScreen();

        assertTrue(tapMenu(screen, R.id.action_help));

        Intent help = shadowOf(screen).getNextStartedActivity();
        assertEquals(Intent.ACTION_VIEW, help.getAction());
        assertEquals(Global.HELP_URL, help.getDataString());
        assertNull(help.getExtras());
        assertNull(help.getData().getQuery());
    }

    @Test
    public void helpWorksWithoutABrowser() {
        ActivityMain screen = mainScreen();
        ShadowApplication shadow = Shadow.extract(app);
        shadow.checkActivities(true); // like Android: an exception if no app can show it

        assertTrue(tapMenu(screen, R.id.action_help));

        TextView message = ShadowDialog.getLatestDialog().findViewById(R.id.infoMessage);
        assertEquals(Global.HELP_URL, message.getText().toString());
    }

    /** Does something when a scan is halfway: it can take a while, and the user does not wait. */
    private void scan(Runnable halfway) {
        Global.packageMax = Integer.MAX_VALUE; // not before the scan has started
        ReflectionHelpers.setStaticField(Global.class, "mContext", new ContextWrapper(app) {
            private boolean done = false;

            @Override
            public PackageManager getPackageManager() {
                if (!done && Global.packageCurrent >= Global.packageMax / 2) {
                    done = true;
                    halfway.run();
                }
                return super.getPackageManager();
            }
        });
        try {
            Global.getAppList();
        } finally {
            ReflectionHelpers.setStaticField(Global.class, "mContext", app);
        }
        ShadowLooper.idleMainLooper();
        assertEquals(Global.APPLIST_DONE, Global.appListState);
    }

    @Test
    public void listIsCompleteIfTheUserSortsItDuringAScan() {
        for (int i = 0; i < 6; i++) {
            installAllowed("app" + i, 11000 + i);
        }
        ActivityMain screen = mainScreen();
        ListView list = screen.findViewById(R.id.listViewApps);
        waitForAppList();
        assertEquals(6, list.getCount());

        scan(() -> {
            screen.updateAppListCopy(); // so do "Sort View" and "View System Apps"
            assertEquals(6, list.getCount());
        });

        assertEquals(6, list.getCount());
    }

    @Test
    public void listIsCompleteIfTheUserLooksAroundDuringTheFirstScan() {
        for (int i = 0; i < 6; i++) {
            installAllowed("app" + i, 11000 + i);
        }
        newProcess();
        Global.appListState = Global.APPLIST_DOING;
        ActivityMain screen = Robolectric.buildActivity(ActivityMain.class).setup().get();
        Global.appListState = 0;

        scan(() -> {
            tapMenu(screen, R.id.action_apps_system);
            tapMenu(screen, R.id.action_apps_system); // and back
        });

        assertEquals(6, ((ListView) screen.findViewById(R.id.listViewApps)).getCount());
    }

    @Test
    public void uninstalledAppLeavesTheAppsItSharedAUidWith() {
        install("alpha.app", ALPHA, "Alpha");
        install("beta.app", ALPHA, "Beta");
        ActivityMain screen = mainScreen();
        waitForAppList();
        assertEquals("_Apps (UID " + ALPHA + ")", text(row(screen, ALPHA), R.id.activity_main_row_app_name));

        uninstall("beta.app");
        Global.getAppList();
        ShadowLooper.idleMainLooper();

        assertEquals("Alpha", text(row(screen, ALPHA), R.id.activity_main_row_app_name));
        assertEquals(Collections.singleton("alpha.app"), Global.appListFW.get(ALPHA).appInfoExtra.keySet());
    }

    /** Like Android: an exception if no app can show it. */
    private void nothingCanOpen() {
        ((ShadowApplication) Shadow.extract(app)).checkActivities(true);
        ShadowToast.reset();
    }

    private void assertSaysThatItCannotOpen() {
        ShadowLooper.idleMainLooper();
        assertEquals(app.getString(R.string.cannot_open), ShadowToast.getTextOfLatestToast());
    }

    @Test
    public void phoneWithoutVpnSettingsDoesNotCrash() {
        prefs.edit().putBoolean("settingsFirewallOnBoot", false).commit();
        ActivityMain screen = mainScreen();
        Global.getSettings();
        for (int item : new int[]{R.id.action_boot, R.id.action_always}) {
            Dialog dialog = choose(screen, item);
            nothingCanOpen();
            dialog.findViewById(R.id.infoButton).performClick();
            assertSaysThatItCannotOpen();
        }
    }

    @Test
    public void phoneThatDoesNotAllowVpnsDoesNotCrash() {
        ActivityMain screen = mainScreen();
        ShadowVpnService.setPrepareResult(new Intent("consent"));
        nothingCanOpen();

        screen.findViewById(R.id.activity_main_firewall_icon).performClick();
        ShadowDialog.getLatestDialog().findViewById(R.id.yesButton).performClick();

        assertSaysThatItCannotOpen();
        assertFalse(Global.getFirewallState());
    }

    @Test
    public void phoneWithoutAppsToShareWithDoesNotCrash() {
        nothingCanOpen();

        Logs.shareLogcat();

        assertSaysThatItCannotOpen();
    }

    // Unless the user says no. Other settings must not decide it for them
    @Test
    public void firewallOnBootIsOnUntilTheUserTurnsItOff() {
        assertTrue(Global.settingsEnableBoot);
        ActivityMain screen = mainScreen();
        tapMenu(screen, R.id.action_apps_system);
        assertFalse(prefs.contains("settingsFirewallOnBoot"));

        tapMenu(screen, R.id.action_boot);
        Global.getSettings();

        assertFalse(Global.settingsEnableBoot);
        assertFalse(prefs.getBoolean("settingsFirewallOnBoot", true));
    }
}
