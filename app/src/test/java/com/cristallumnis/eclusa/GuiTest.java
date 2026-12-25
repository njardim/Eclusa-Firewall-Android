package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.LocaleManager;
import android.app.NotificationManager;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.RectF;
import android.provider.Settings;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** A crash in the GUI takes the firewall down with it. */
public class GuiTest extends FirewallTestCase {

    private static final int ALPHA = 10300;
    private static final int BETA = 10301;
    private static final int PUSH = 10302;
    private static final String PUSH_SERVICE = "com.google.android.gms";

    private void type(Activity activity, String text) {
        ((EditText) activity.findViewById(R.id.search_text)).setText(text);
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
        Activity screen = Robolectric.buildActivity(Widget2Configure.class, intent).setup().get();
        tap(screen, uid);
        assertTrue(screen.isFinishing());
        assertEquals(Activity.RESULT_OK, shadowOf(screen).getResultCode());
    }

    private void tapWidget(int id) {
        widgets().getViewFor(id).findViewById(R.id.widget2_badge).performClick();
        ShadowLooper.idleMainLooper();
    }

    private void assertBadge(int drawable, int id) {
        ImageView badge = widgets().getViewFor(id).findViewById(R.id.widget2_badge);
        assertEquals(drawable, shadowOf(badge.getDrawable()).getCreatedFromResId());
    }

    @Test
    public void eachWidgetBlocksItsOwnApp() {
        installAllowed("alpha.app", ALPHA);
        installAllowed("beta.app", BETA);
        addWidget(11);
        addWidget(22);
        configureWidget(11, ALPHA);
        configureWidget(22, BETA);
        send(service(), Global.FIREWALL_START);
        ShadowLooper.idleMainLooper();

        tapWidget(22);

        assertEquals("Alpha", Rules.ALLOWED, Rules.get(ALPHA));
        assertEquals("Beta", Rules.BLOCKED, Rules.get(BETA));
        assertBadge(R.drawable.badge_off, 11);
        assertBadge(R.drawable.badge_on, 22);
    }

    /** Then no app is blocked, whatever its rule says. */
    @Test
    public void widgetOfAnAppOpensTheAppWhileTheFirewallIsOff() {
        installBlocked("alpha.app", ALPHA);
        addWidget(11);
        configureWidget(11, ALPHA);
        assertBadge(R.drawable.badge_off, 11);
        ShadowApplication shadow = Shadow.extract(app);
        shadow.clearNextStartedActivities();

        tapWidget(11);

        assertEquals(ActivityMain.class.getName(), shadow.getNextStartedActivity().getComponent().getClassName());
        assertTrue(Rules.isBlocked(Rules.get(ALPHA)));
    }

    @Test
    public void widgetOfAnUninstalledAppAsksForAnother() {
        installAllowed("alpha.app", ALPHA);
        addWidget(11);
        configureWidget(11, ALPHA);
        uninstall("alpha.app");
        Global.updateMyWidgets();
        ShadowLooper.idleMainLooper();
        ShadowApplication shadow = Shadow.extract(app);
        shadow.clearNextStartedActivities();

        tapWidget(11);

        Intent configure = shadow.getNextStartedActivity();
        assertEquals(Widget2Configure.class.getName(), configure.getComponent().getClassName());
        assertEquals(11, configure.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0));
    }

    @Test
    public void nothingIsLeftOfARemovedWidget() {
        installAllowed("alpha.app", ALPHA);
        addWidget(11);
        configureWidget(11, ALPHA);
        assertEquals("alpha.app", Rules.getWidgetPackage(11));

        new Widget2Provider().onReceive(app, new Intent(AppWidgetManager.ACTION_APPWIDGET_DELETED)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 11));

        assertNull(Rules.getWidgetPackage(11));
    }

    /** Other apps can open that screen. */
    @Test
    public void nothingToConfigureWithoutAWidget() {
        assertTrue(Robolectric.buildActivity(Widget2Configure.class).create().get().isFinishing());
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

    private AlertDialog choose(ActivityMain screen, int menuItem) {
        tapMenu(screen, menuItem);
        return latestDialog();
    }

    private static AlertDialog latestDialog() {
        return (AlertDialog) ShadowDialog.getLatestDialog();
    }

    private static void press(int button) {
        latestDialog().getButton(button).performClick();
        ShadowLooper.idleMainLooper();
    }

    private String message(AlertDialog dialog) {
        return text(dialog.getWindow().getDecorView(), android.R.id.message);
    }

    private void tap(Activity screen, int uid) {
        row(screen, uid).findViewById(R.id.activity_main_row_app).performClick();
    }

    @Test
    public void firstTapAllowsANewAppThatIsBlocked() {
        install("alpha.app", ALPHA, "Alpha");
        ActivityMain screen = mainScreen();
        assertEquals(Rules.NEW_BLOCKED, Rules.get(ALPHA));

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
        send(service(), Global.FIREWALL_START);
        ShadowLooper.idleMainLooper();
        assertBadge(R.drawable.badge_off, 11);

        choose(mainScreen(), R.id.action_apps_toggle);
        press(AlertDialog.BUTTON_POSITIVE);

        assertEquals(Rules.BLOCKED, Rules.get(ALPHA));
        assertBadge(R.drawable.badge_on, 11);
    }

    @Test
    public void theBadgeOfAWidgetIsOnItsTileInACellOfAnyShape() {
        for (int[] cell : new int[][]{{200, 200}, {200, 300}, {300, 200}}) {
            View widget = View.inflate(Global.getContext(), R.layout.widget2_layout, null);
            widget.measure(View.MeasureSpec.makeMeasureSpec(cell[0], View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(cell[1], View.MeasureSpec.EXACTLY));
            widget.layout(0, 0, cell[0], cell[1]);

            // The badge has a border, and the icon a padding
            RectF icon = drawnAt(widget, R.id.widget2_icon);
            RectF badge = drawnAt(widget, R.id.widget2_badge);
            assertEquals(icon.centerX(), badge.centerX(), 1);
            assertEquals(icon.centerY(), badge.centerY(), 1);
            assertTrue(badge.contains(icon));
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

    private View row(Activity screen, int uid) {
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

        choose(screen, R.id.action_apps_toggle);
        press(AlertDialog.BUTTON_POSITIVE);
        assertEquals(app.getString(R.string.push_service_block, "Google Play services"), message(latestDialog()));
        press(AlertDialog.BUTTON_NEGATIVE);

        assertEquals(Rules.BLOCKED, Rules.get(BETA));
        assertEquals(Rules.ALLOWED, Rules.get(PUSH));
        assertFalse(Rules.blocked().contains(PUSH_SERVICE));

        choose(screen, R.id.action_apps_toggle); // and it asks every time
        press(AlertDialog.BUTTON_POSITIVE);
        assertEquals(app.getString(R.string.push_service_block, "Google Play services"), message(latestDialog()));
        press(AlertDialog.BUTTON_POSITIVE);
        assertEquals(Rules.BLOCKED, Rules.get(PUSH));
    }

    private void tapYes(ActivityMain screen, int uid, boolean asks) {
        Dialog before = ShadowDialog.getLatestDialog();
        tap(screen, uid);
        Dialog dialog = ShadowDialog.getLatestDialog();
        assertEquals(asks, dialog != before);
        if (asks) {
            press(AlertDialog.BUTTON_POSITIVE);
        }
    }

    // It stays the choice of the user
    @Test
    public void notificationsCanBeBlockedAfterAWarning() {
        installPushService(ApplicationInfo.FLAG_SYSTEM);
        ActivityMain screen = systemApps();
        tapYes(screen, PUSH, false);

        tap(screen, PUSH);
        press(AlertDialog.BUTTON_NEGATIVE);
        assertEquals(Rules.ALLOWED, Rules.get(PUSH));

        tapYes(screen, PUSH, true);
        assertEquals(Rules.BLOCKED, Rules.get(PUSH));

        // Nothing to ask if it is blocked already
        AlertDialog toggleAll = choose(screen, R.id.action_apps_toggle);
        press(AlertDialog.BUTTON_POSITIVE);
        assertEquals(toggleAll, latestDialog());
        assertEquals(Rules.BLOCKED, Rules.get(PUSH));
    }

    private void assertAllowed(int uid, boolean allowed) {
        assertEquals(allowed, !Rules.isBlocked(Rules.get(uid)));
    }

    /** One tap on a widget must not silence every app. */
    @Test
    public void widgetOfThePushServiceAsksBeforeItBlocks() {
        installPushService(ApplicationInfo.FLAG_SYSTEM);
        addWidget(11);
        Global.getAppList();
        Rules.setWidget(11, PUSH);
        send(service(), Global.FIREWALL_START);
        ShadowLooper.idleMainLooper();
        assertAllowed(PUSH, false); // it was new
        ShadowApplication shadow = Shadow.extract(app);
        shadow.clearNextStartedActivities();

        tapWidget(11);
        assertAllowed(PUSH, true);
        assertNull(shadow.getNextStartedActivity());

        tapWidget(11);
        assertAllowed(PUSH, true);
        Intent ask = shadow.getNextStartedActivity();
        assertEquals(ActivityMain.class.getName(), ask.getComponent().getClassName());

        prefs.edit().putBoolean("settingsAlwaysOnAsked", true).commit();
        ActivityController<ActivityMain> main = Robolectric.buildActivity(ActivityMain.class).setup();
        ShadowLooper.idleMainLooper();
        ShadowDialog.reset();
        main.pause().newIntent(ask).resume();
        ShadowLooper.idleMainLooper();
        assertEquals(app.getString(R.string.push_service_block, "Google Play services"), message(latestDialog()));
        press(AlertDialog.BUTTON_NEGATIVE);
        assertAllowed(PUSH, true);

        main.pause().resume(); // it does not ask again
        ShadowLooper.idleMainLooper();
        assertEquals(1, ShadowDialog.getShownDialogs().size());

        main.pause().newIntent(new Intent(ask).putExtras(ask)
                .putExtra(ActivityMain.EXTRA_BLOCK_PUSH_SERVICE, true)).resume();
        ShadowLooper.idleMainLooper();
        press(AlertDialog.BUTTON_POSITIVE);
        assertAllowed(PUSH, false);
    }

    /** Two quick taps: the second one comes before the widget shows what the first one did. */
    @Test
    public void quickSecondTapDoesNotBlockThePushService() {
        installPushService(ApplicationInfo.FLAG_SYSTEM);
        addWidget(11);
        Global.getAppList();
        Rules.setWidget(11, PUSH);
        Intent tap = new Intent(Global.TOGGLEAPP).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 11);

        new Widget2Provider().onReceive(app, tap);
        new Widget2Provider().onReceive(app, tap);

        assertAllowed(PUSH, true);
    }

    /** Or nothing would seem to happen if the user does not want notifications. */
    @Test
    public void widgetOpensTheAppIfTheUserHasToAgreeFirst() {
        ShadowVpnService.setPrepareResult(new Intent("consent"));
        ShadowApplication shadow = Shadow.extract(app);
        shadow.clearNextStartedActivities();

        new Widget1Provider().onReceive(app, new Intent(Global.TOGGLE));

        assertNull(nextCommand());
        assertEquals(ActivityMain.class.getName(), shadow.getNextStartedActivity().getComponent().getClassName());
        ActivityMain screen = mainScreen();
        ShadowLooper.idleMainLooper();
        assertEquals(app.getString(R.string.enable_firewall_message), message(latestDialog()));
        press(AlertDialog.BUTTON_POSITIVE);
        assertEquals("consent", shadowOf(screen).getNextStartedActivityForResult().intent.getAction());
    }

    // Not as "_Apps (UID 10302)", where nobody would look for it
    @Test
    public void theListSaysWhereNotificationsComeFrom() {
        installPushService(ApplicationInfo.FLAG_SYSTEM);

        View row = row(systemApps(), PUSH);

        assertEquals("Google Play services", text(row, R.id.activity_main_row_app_name));
        assertEquals(app.getString(R.string.push_service_blocked), text(row, R.id.activity_main_row_app_note));
        Spanned note = (Spanned) ((TextView) row.findViewById(R.id.activity_main_row_app_note)).getText();
        ForegroundColorSpan color = note.getSpans(0, note.length(), ForegroundColorSpan.class)[0];
        assertEquals(app.getColor(R.color.blocked), color.getForegroundColor());
        assertEquals("Blocked:", note.subSequence(note.getSpanStart(color), note.getSpanEnd(color)).toString());
    }

    // Any app can call itself that on a phone without Google
    @Test
    public void onlyThePushServiceOfThePhoneIsSpecial() {
        installPushService(0);
        ActivityMain screen = mainScreen();
        tapYes(screen, PUSH, false);
        assertEquals(Rules.ALLOWED, Rules.get(PUSH));

        choose(screen, R.id.action_apps_toggle);
        press(AlertDialog.BUTTON_POSITIVE);

        assertEquals(Rules.BLOCKED, Rules.get(PUSH));
    }

    private void opensSearchWithoutLeaks(Class<? extends Activity> screen, int icon) {
        Activity activity = Robolectric.buildActivity(screen).setup().get();
        EditText text = activity.findViewById(R.id.search_text);
        int before = listeners(text);
        for (int i = 0; i < 3; i++) {
            activity.findViewById(icon).performClick();
            assertEquals(View.VISIBLE, activity.findViewById(R.id.search_bar).getVisibility());
            activity.findViewById(icon).performClick();
            assertEquals(View.GONE, activity.findViewById(R.id.search_bar).getVisibility());
        }
        assertEquals(before, listeners(text));
    }

    private int listeners(EditText text) {
        Collection<?> listeners = ReflectionHelpers.getField(text, "mListeners");
        return listeners == null ? 0 : listeners.size();
    }

    @Test
    public void searchDoesNotAddAListenerEachTime() {
        opensSearchWithoutLeaks(ActivityMain.class, R.id.activity_main_filter_icon);
        opensSearchWithoutLeaks(Widget2Configure.class, R.id.activity_main_filter_icon);
        opensSearchWithoutLeaks(ActivityLogs.class, R.id.activity_logs_search_icon);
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

    private void clearsSearch(Class<? extends Activity> screen, int icon) {
        Activity activity = Robolectric.buildActivity(screen).setup().get();
        activity.findViewById(icon).performClick();
        View clear = activity.findViewById(R.id.search_clear);
        assertEquals(View.GONE, clear.getVisibility());

        type(activity, "a");
        assertEquals(View.VISIBLE, clear.getVisibility());
        clear.performClick();

        assertEquals("", text(activity.getWindow().getDecorView(), R.id.search_text));
        assertEquals(View.GONE, clear.getVisibility());
        assertEquals(View.VISIBLE, activity.findViewById(R.id.search_bar).getVisibility()); // to type something else
    }

    @Test
    public void searchCanBeCleared() {
        clearsSearch(ActivityMain.class, R.id.activity_main_filter_icon);
        clearsSearch(Widget2Configure.class, R.id.activity_main_filter_icon);
        clearsSearch(ActivityLogs.class, R.id.activity_logs_search_icon);
    }

    private List<String> listed(ActivityMain screen) {
        ListView list = screen.findViewById(R.id.listViewApps);
        List<String> names = new ArrayList<>();
        for (int i = 0; i < list.getCount(); i++) {
            names.add(((AppInfo) list.getItemAtPosition(i)).name);
        }
        return names;
    }

    /** A tap must not move an app away from the finger, but the user can ask for the right order. */
    @Test
    public void refreshSortsTheList() {
        installAllowed("alpha.app", ALPHA);
        installBlocked("beta.app", BETA);
        installAllowed("gamma.app", PUSH);
        prefs.edit().putInt("settingsSortOption", 1).commit();
        ActivityMain screen = mainScreen();
        waitForAppList();
        ShadowLooper.idleMainLooper();
        assertEquals(Arrays.asList("alpha.app", "gamma.app", "beta.app"), listed(screen));

        tap(screen, BETA);
        Global.getAppList(); // as when the user comes back
        ShadowLooper.idleMainLooper();
        assertEquals(Arrays.asList("alpha.app", "gamma.app", "beta.app"), listed(screen));

        tapMenu(screen, R.id.action_refresh);
        waitForAppList();
        ShadowLooper.idleMainLooper();
        assertEquals(Arrays.asList("alpha.app", "beta.app", "gamma.app"), listed(screen));
    }

    /** The apps have other names then, so the old order looks random. */
    @Test
    public void languageSortsTheList() {
        install("browser.app", ALPHA, "Browser");
        install("calendar.app", BETA, "Calendar");
        ActivityMain screen = mainScreen();
        waitForAppList();
        ShadowLooper.idleMainLooper();
        assertEquals(Arrays.asList("Browser", "Calendar"), listed(screen));

        RuntimeEnvironment.setQualifiers("pt");
        install("browser.app", ALPHA, "Navegador");
        install("calendar.app", BETA, "Agenda");
        app.onConfigurationChanged(app.getResources().getConfiguration()); // as Android does
        waitForAppList();
        ShadowLooper.idleMainLooper();
        assertEquals(Arrays.asList("Agenda", "Navegador"), listed(screen));
    }

    /** Android would warn about it, and the user would not know why. */
    @Test
    public void explainsPrivateDnsBeforeTheFirewallStarts() {
        privateDns("one.one.one.one");
        ActivityMain screen = mainScreen();

        screen.findViewById(R.id.activity_main_firewall_icon).performClick();
        press(AlertDialog.BUTTON_POSITIVE);
        assertEquals(app.getString(R.string.dns_info), message(latestDialog()));
        assertNull(nextCommand());

        press(AlertDialog.BUTTON_POSITIVE);
        assertEquals(Global.FIREWALL_START, nextCommand());
        assertNull(nextCommand());
        assertTrue(Global.blocksDns());
        assertFalse(Global.isDnsWarningNew());
    }

    @Test
    public void userCanAllowDnsBeforeTheFirewallStarts() {
        privateDns("one.one.one.one");
        ActivityMain screen = mainScreen();
        screen.findViewById(R.id.activity_main_firewall_icon).performClick();
        press(AlertDialog.BUTTON_POSITIVE);

        press(AlertDialog.BUTTON_NEGATIVE);

        assertFalse(Global.blocksDns());
        assertEquals(Global.FIREWALL_START, nextCommand());
    }

    /** If the user closes it in another way they have not taken the risk. */
    @Test
    public void dnsStaysBlockedWithoutAnAnswer() {
        privateDns("one.one.one.one");
        ActivityMain screen = mainScreen();
        screen.findViewById(R.id.activity_main_firewall_icon).performClick();
        press(AlertDialog.BUTTON_POSITIVE);

        latestDialog().cancel();
        ShadowLooper.idleMainLooper();

        assertTrue(Global.blocksDns());
        assertEquals(Global.FIREWALL_START, nextCommand());
    }

    /** Android starts the screen again, and closes the question. */
    @Test
    public void firewallStartsAlthoughTheUserTurnsThePhone() {
        privateDns("one.one.one.one");
        ActivityController<ActivityMain> screen = Robolectric.buildActivity(ActivityMain.class).setup();
        screen.get().findViewById(R.id.activity_main_firewall_icon).performClick();
        press(AlertDialog.BUTTON_POSITIVE);
        AlertDialog closed = latestDialog();

        screen.recreate();
        ShadowLooper.idleMainLooper();
        assertNotSame(closed, latestDialog());
        assertEquals(app.getString(R.string.dns_info), message(latestDialog()));
        assertNull(nextCommand());
        press(AlertDialog.BUTTON_POSITIVE);

        assertEquals(Global.FIREWALL_START, nextCommand());
    }

    /** Android does not test it then: nothing to explain. */
    @Test
    public void saysNothingAboutDnsWithoutAProvider() {
        for (String mode : new String[]{null, "opportunistic", "off"}) {
            privateDns("one.one.one.one");
            Settings.Global.putString(app.getContentResolver(), "private_dns_mode", mode);
            assertFalse(Global.isDnsWarningNew());
            assertFalse(menuItem(mainScreen(), R.id.action_dns).isVisible());
        }
    }

    /** The user can turn the firewall on without us, and choose a provider later. */
    @Test
    public void asksOneThingAtATime() {
        privateDns("one.one.one.one");
        ActivityMain screen = startedFirewall();

        assertEquals(app.getString(R.string.dns_info), message(latestDialog()));
        assertEquals(1, ShadowDialog.getShownDialogs().size());
        press(AlertDialog.BUTTON_POSITIVE);
        assertEquals(app.getString(R.string.always_on_info), message(latestDialog()));
        assertEquals(2, ShadowDialog.getShownDialogs().size());
        press(AlertDialog.BUTTON_NEGATIVE);

        Global.setFirewallState(true);
        ShadowLooper.idleMainLooper();
        assertEquals(2, ShadowDialog.getShownDialogs().size());
        assertFalse(screen.isFinishing());
    }

    @Test
    public void quickTapsOnTheShieldAskOnce() {
        ActivityMain screen = mainScreen();
        ShadowLooper.idleMainLooper();
        ShadowDialog.reset();

        screen.findViewById(R.id.activity_main_firewall_icon).performClick();
        screen.findViewById(R.id.activity_main_firewall_icon).performClick();

        assertEquals(1, ShadowDialog.getShownDialogs().size());
    }

    private Menu openMenu(ActivityMain screen) {
        screen.findViewById(R.id.activity_main_menu_icon).performClick();
        return ShadowPopupMenu.getLatestPopupMenu().getMenu();
    }

    private MenuItem menuItem(ActivityMain screen, int item) {
        return openMenu(screen).findItem(item);
    }

    /** The user finds it blocked, right after "Always-on VPN". */
    @Test
    public void menuShowsDnsOnceThereIsAProvider() {
        ActivityMain screen = mainScreen();
        assertFalse(menuItem(screen, R.id.action_dns).isVisible());

        privateDns("one.one.one.one");
        assertTrue(menuItem(screen, R.id.action_dns).isVisible());
        assertTrue(menuItem(screen, R.id.action_dns).isChecked());

        Global.setBlocksDns(false);
        assertFalse(menuItem(screen, R.id.action_dns).isChecked());

        privateDns("dns.google");
        assertTrue(menuItem(screen, R.id.action_dns).isChecked());

        privateDns(null);
        assertFalse(menuItem(screen, R.id.action_dns).isVisible());

        Menu menu = openMenu(screen);
        int dns = 0;
        while (menu.getItem(dns).getItemId() != R.id.action_dns) {
            dns++;
        }
        assertEquals(R.id.action_always, menu.getItem(dns - 1).getItemId());
        assertEquals(R.id.action_apps_sort, menu.getItem(dns + 1).getItemId());
    }

    @Test
    public void menuExplainsTheRiskOfAllowingDns() {
        privateDns("one.one.one.one");
        ActivityMain screen = mainScreen();

        assertEquals(app.getString(R.string.dns_info), message(choose(screen, R.id.action_dns)));
        assertTrue(Global.blocksDns());
        press(AlertDialog.BUTTON_NEGATIVE);
        assertFalse(Global.blocksDns());

        ShadowDialog.reset();
        tapMenu(screen, R.id.action_dns); // back to the safe one
        assertNull(latestDialog());
        assertTrue(Global.blocksDns());
    }

    private List<String> languageMenu(AlertDialog dialog) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < dialog.getListView().getCount(); i++) {
            names.add(dialog.getListView().getItemAtPosition(i).toString());
        }
        return names;
    }

    @Test
    public void userCanChooseTheLanguage() {
        TranslationTest.listLanguages();
        LocaleManager android = app.getSystemService(LocaleManager.class);
        ActivityMain screen = mainScreen();
        ListView list = choose(screen, R.id.action_language).getListView();
        List<String> names = languageMenu(latestDialog());
        assertEquals(50, names.size());
        assertEquals("System language", names.get(0));
        assertEquals(0, list.getCheckedItemPosition());

        int portuguese = names.indexOf("Português");
        shadowOf(list).performItemClick(portuguese);
        ShadowLooper.idleMainLooper();
        assertEquals("pt", android.getApplicationLocales().toLanguageTags());

        list = choose(screen, R.id.action_language).getListView();
        assertEquals(portuguese, list.getCheckedItemPosition());
        shadowOf(list).performItemClick(0);
        ShadowLooper.idleMainLooper();
        assertTrue(android.getApplicationLocales().isEmpty());
    }

    /** Android has them, and does not ask us again. */
    @Test
    public void notificationsChangeTheirLanguageWithTheApp() {
        ServiceFW service = service();
        send(service, Global.FIREWALL_WIDGET);
        NotificationManager manager = app.getSystemService(NotificationManager.class);
        manager.notify(Global.NOTIFICATION_ON, Global.notificationOn());
        assertEquals("The firewall is ON", notificationText(Global.NOTIFICATION_ON));

        RuntimeEnvironment.setQualifiers("pt");
        app.onConfigurationChanged(app.getResources().getConfiguration()); // as Android does

        assertEquals("A firewall está LIGADA", notificationText(Global.NOTIFICATION_ON));
        assertEquals("Firewall LIGADA ou DESLIGADA",
                manager.getNotificationChannel(Global.CHANNEL_START_STOP).getName().toString());
    }

    /** Android starts the screen again when the language changes. */
    @Test
    public void newScreenShowsTheSameApps() {
        installPushService(ApplicationInfo.FLAG_SYSTEM);
        installAllowed("alpha.app", ALPHA);
        Global.getAppList();
        ActivityController<ActivityMain> screen = Robolectric.buildActivity(ActivityMain.class).setup();
        screen.get().findViewById(R.id.activity_main_filter_icon).performClick();
        type(screen.get(), "alpha");
        tapMenu(screen.get(), R.id.action_apps_system);
        type(screen.get(), "nothing"); // whatever is left there
        ActivityMain again = screen.recreate().get();
        ShadowLooper.idleMainLooper();

        assertEquals("", text(again.getWindow().getDecorView(), R.id.search_text));
        assertEquals(Collections.singletonList("Google Play services"), listed(again));
    }

    /** Many people do not type them, and Turkish has two kinds of i. */
    @Test
    public void searchIgnoresAccentsAndCapitals() {
        String[][] finds = {{"pt", "Câmara", "camara"}, {"pt", "Camara", "Câmara"}, {"pt", "Definições", "DEFINICOES"},
                {"tr", "Internet Radio", "internet"}, {"az", "Internet Radio", "INTERNET"}, {"tr", "Işık", "ışık"},
                {"tr", "IŞIK", "isik"}, {"en", "İstanbul", "istanbul"}, {"el", "Κάμερα", "καμερα"}, {"ru", "Йога", "йога"}};
        Locale before = Locale.getDefault();
        try {
            for (String[] find : finds) {
                Locale.setDefault(Locale.forLanguageTag(find[0]));
                AppInfo info = new AppInfo(ALPHA);
                info.name = find[1];
                AppInfoAdapter apps = new AppInfoAdapter(app, tapped -> {});
                apps.setApps(Collections.singletonList(info));
                LogAdapter log = new LogAdapter(app);
                log.setLines(Collections.singletonList("Block App: " + find[1]));

                apps.search(find[2]);
                log.search(find[2]);
                assertEquals(find[2], 1, apps.getCount());
                assertEquals(find[2], 1, log.getCount());

                apps.search("x");
                assertEquals(0, apps.getCount());
            }
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    public void accentsDoNotChangeTheOrder() {
        List<AppInfo> apps = new ArrayList<>();
        for (String name : new String[]{"Zebra", "Camera", "câmara", "Correio", "Énergie", "Eclusa"}) {
            AppInfo app = new AppInfo(apps.size());
            app.name = name;
            apps.add(app);
        }

        AppInfo.sort(apps, AppInfo.SORT_NAME);

        StringBuilder sorted = new StringBuilder();
        apps.forEach(app -> sorted.append(app.name).append(' '));
        assertEquals("câmara Camera Correio Eclusa Énergie Zebra ", sorted.toString());
    }

    private Dialog enterSubnet(String... parts) {
        Dialog dialog = choose(mainScreen(), R.id.action_subnet);
        int[] fields = {R.id.subnet1, R.id.subnet2, R.id.subnet3, R.id.subnet4, R.id.subnetMask};
        for (int i = 0; i < fields.length; i++) {
            ((EditText) dialog.findViewById(fields[i])).setText(parts[i]);
        }
        press(AlertDialog.BUTTON_POSITIVE);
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
        assertEquals("Дозволити доступ до інтернету", app.getString(R.string.apps_header));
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

        assertEquals(Global.HELP_URL, message(latestDialog()));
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
            screen.showApps(); // so do "Sort View" and "View System Apps"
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
        assertEquals(Collections.singleton("alpha.app"), Global.appListFW.get(ALPHA).packages.keySet());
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
        ActivityMain screen = mainScreen();
        Global.setFirewallState(true);
        choose(screen, R.id.action_always);
        nothingCanOpen();
        press(AlertDialog.BUTTON_POSITIVE);
        assertSaysThatItCannotOpen();
    }

    @Test
    public void phoneThatDoesNotAllowVpnsDoesNotCrash() {
        ActivityMain screen = mainScreen();
        ShadowVpnService.setPrepareResult(new Intent("consent"));
        nothingCanOpen();

        screen.findViewById(R.id.activity_main_firewall_icon).performClick();
        press(AlertDialog.BUTTON_POSITIVE);

        assertSaysThatItCannotOpen();
        assertFalse(Global.getFirewallState());
    }

    @Test
    public void phoneWithoutAppsToShareWithDoesNotCrash() {
        nothingCanOpen();

        Logs.share();

        assertSaysThatItCannotOpen();
    }

    private ActivityMain startedFirewall() {
        ActivityMain screen = mainScreen();
        ShadowLooper.idleMainLooper();
        ShadowDialog.reset();
        Global.setFirewallState(true);
        ShadowLooper.idleMainLooper();
        return screen;
    }

    /** Only the user can turn it on, and most would never find it. */
    @Test
    public void suggestsTheAlwaysOnVpnOnce() {
        ActivityMain screen = startedFirewall();

        assertEquals(app.getString(R.string.always_on_info), message(latestDialog()));
        Global.setFirewallState(true); // once is enough
        ShadowLooper.idleMainLooper();
        assertEquals(1, ShadowDialog.getShownDialogs().size());
        press(AlertDialog.BUTTON_POSITIVE);

        assertEquals(Settings.ACTION_VPN_SETTINGS, shadowOf(screen).getNextStartedActivity().getAction());
        startedFirewall();
        assertNull(latestDialog());
    }

    @Test
    public void doesNotSuggestWhatIsOnAlready() {
        ShadowFirewall.alwaysOn = true;

        startedFirewall();

        assertNull(latestDialog());
    }

    /** Android does not list us there before the user has let us be the VPN. */
    @Test
    public void alwaysOnVpnNeedsTheFirewallOnFirst() {
        prefs.edit().putBoolean("settingsAlwaysOnAsked", true).commit();
        ActivityMain screen = mainScreen();

        assertEquals(app.getString(R.string.enable_firewall_message), message(choose(screen, R.id.action_always)));
        press(AlertDialog.BUTTON_POSITIVE);
        send(service(), nextCommand());
        ShadowLooper.idleMainLooper();

        assertEquals(app.getString(R.string.always_on_info), message(latestDialog()));
    }

    /** The user can only see the difference here. */
    @Test
    public void shieldShowsIfTheFirewallIsOn() {
        ActivityMain screen = mainScreen();
        ImageView shield = screen.findViewById(R.id.activity_main_firewall_icon);
        assertEquals(R.drawable.ic_shield_off, shadowOf(shield.getDrawable()).getCreatedFromResId());

        Global.setFirewallState(true);
        ShadowLooper.idleMainLooper();
        assertEquals(R.drawable.ic_shield_on, shadowOf(shield.getDrawable()).getCreatedFromResId());
        assertEquals("Eclusa Firewall", text(screen.getWindow().getDecorView(), R.id.activity_main_title));
    }

    /** Every time that the user comes back there is a scan, and it must not undo what they did. */
    @Test
    public void scanKeepsTheSearchAndWhatIsOpen() {
        installAllowed("alpha.app", ALPHA);
        installAllowed("beta.app", BETA);
        ActivityMain screen = mainScreen();
        ListView list = screen.findViewById(R.id.listViewApps);
        screen.findViewById(R.id.activity_main_filter_icon).performClick();
        type(screen, "alpha");
        row(screen, ALPHA).findViewById(R.id.activity_main_row_app_icon).performClick();

        install("gamma.app", PUSH, "Gamma");
        Global.getAppList();
        ShadowLooper.idleMainLooper();

        assertEquals(1, list.getCount());
        assertEquals(View.VISIBLE, row(screen, ALPHA).findViewById(R.id.activity_main_row_app_expand).getVisibility());
        ViewGroup details = row(screen, ALPHA).findViewById(R.id.activity_main_row_app_expand);
        assertTrue(details.getChildCount() > 0);
    }

    @Test
    public void newAppsAreShownUntilTheUserHasSeenThem() {
        mainScreen(); // the first scan: these are not new
        install("alpha.app", ALPHA, "Alpha");
        ActivityMain screen = mainScreen();

        AlertDialog dialog = latestDialog();
        assertEquals(app.getString(R.string.new_apps), text(dialog.getWindow().getDecorView(),
                app.getResources().getIdentifier("alertTitle", "id", "android")));
        assertEquals(1, dialog.findViewById(android.R.id.custom) == null ? 0
                : ((ListView) ((ViewGroup) dialog.findViewById(android.R.id.custom)).getChildAt(0)).getCount());
        assertEquals(Rules.NEW_BLOCKED, Rules.get(ALPHA));

        press(AlertDialog.BUTTON_POSITIVE);
        assertEquals(Rules.BLOCKED, Rules.get(ALPHA));
        assertFalse(screen.isFinishing());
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
