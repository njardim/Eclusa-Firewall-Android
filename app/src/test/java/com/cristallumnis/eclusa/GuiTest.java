package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.LocaleManager;
import android.app.NotificationManager;
import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.provider.Settings;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ForegroundColorSpan;
import android.text.style.TextAppearanceSpan;
import android.util.SizeF;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.RemoteViews;
import android.widget.TextView;

import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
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
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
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
        Global.scanning = true;
        Activity activity = Robolectric.buildActivity(screen).setup().get();
        View search = activity.findViewById(R.id.activity_main_filter_icon);

        search.performClick();
        type(activity, "a");
        search.performClick(); // closes it

        search.performClick();
        type(activity, "b");
        activity.onBackPressed(); // closes it too
        ShadowLooper.idleMainLooper();
        Global.scanning = false;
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

    private void addWidget(int id, Class<?> widget) {
        AppWidgetProviderInfo info = new AppWidgetProviderInfo();
        info.provider = new ComponentName(app, widget);
        info.initialLayout = R.layout.widget;
        widgets().addBoundWidget(id, info);
    }

    private void addWidget(int id) {
        addWidget(id, Widget2Provider.class);
    }

    private void configureWidget(int id, int uid) {
        Intent intent = new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        Activity screen = Robolectric.buildActivity(Widget2Configure.class, intent).setup().get();
        tap(screen, uid);
        assertTrue(screen.isFinishing());
        assertEquals(Activity.RESULT_OK, shadowOf(screen).getResultCode());
    }

    /** Android opens the screen that the widget asks for. */
    private Activity tapWidget(int id) {
        startedActivities().clearNextStartedActivities();
        widgets().getViewFor(id).findViewById(R.id.widget).performClick();
        ShadowLooper.idleMainLooper();
        Intent question = startedActivities().getNextStartedActivity();
        assertEquals(ActivityConfirm.class.getName(), question.getComponent().getClassName());

        ShadowDialog.reset();
        Activity screen = Robolectric.buildActivity(ActivityConfirm.class, question).setup().get();
        ShadowLooper.idleMainLooper();
        assertEquals(latestDialog() == null, screen.isFinishing());
        return screen;
    }

    private ShadowApplication startedActivities() {
        return Shadow.extract(app);
    }

    /** The widget asked nothing, but opened this screen. */
    private Intent assertOpened(Class<? extends Activity> screen) {
        assertNull(latestDialog());
        Intent opened = startedActivities().getNextStartedActivity();
        assertEquals(screen.getName(), opened.getComponent().getClassName());
        return opened;
    }

    private Drawable image(int id, int part) {
        return ((ImageView) widgets().getViewFor(id).findViewById(part)).getDrawable();
    }

    private void assertShield(int drawable, int id) {
        Drawable shield = image(id, R.id.widget_shield);
        assertEquals(drawable, (shield == null) ? 0 : shadowOf(shield).getCreatedFromResId());
    }

    /** The name below the icon, and what a screen reader says. */
    private void assertSays(String name, String state, int id) {
        assertEquals(name, nameOf(id));
        assertEquals(state, widgets().getViewFor(id).findViewById(R.id.widget).getContentDescription().toString());
    }

    private void startFirewall() {
        send(service(), Global.FIREWALL_START);
        ShadowLooper.idleMainLooper();
        drainStartedServices();
    }

    /** The shield is in color if the app can use the Internet. */
    @Test
    public void eachWidgetChangesItsOwnApp() {
        installAllowed("alpha.app", ALPHA);
        installAllowed("beta.app", BETA);
        addWidget(11);
        addWidget(22);
        configureWidget(11, ALPHA);
        configureWidget(22, BETA);
        startFirewall();
        assertShield(R.drawable.widget_shield_on, 11);
        assertShield(R.drawable.widget_shield_on, 22);
        assertSays("beta.app", "beta.app: Allowed", 22);

        Activity screen = tapWidget(22);
        assertEquals("beta.app", shadowOf(latestDialog()).getTitle());
        assertEquals(app.getString(R.string.widget_block), message(latestDialog()));
        assertEquals("Beta", Rules.ALLOWED, Rules.get(BETA));
        press(AlertDialog.BUTTON_POSITIVE);

        assertTrue(screen.isFinishing());
        assertEquals("Alpha", Rules.ALLOWED, Rules.get(ALPHA));
        assertEquals("Beta", Rules.BLOCKED, Rules.get(BETA));
        assertEquals(Global.FIREWALL_RESTART, nextCommand());
        assertShield(R.drawable.widget_shield_on, 11);
        assertShield(R.drawable.widget_shield_off, 22);
        assertSays("beta.app", "beta.app: Blocked", 22);

        tapWidget(22);
        assertEquals(app.getString(R.string.widget_allow), message(latestDialog()));
        press(AlertDialog.BUTTON_NEGATIVE);
        assertEquals("Beta", Rules.ALLOWED, Rules.get(BETA));
        assertShield(R.drawable.widget_shield_on, 22);
    }

    private int colorOfIcon(int id) {
        return ((BitmapDrawable) image(id, R.id.widget_icon)).getBitmap().getPixel(0, 0);
    }

    /** A black and a white icon have to look different too. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // the other one draws no color filters
    public void allOfAWidgetIsGrayWhileTheFirewallIsOff() {
        installAllowed("alpha.app", ALPHA);
        addWidget(11);
        configureWidget(11, ALPHA);
        for (int color : new int[]{Color.RED, Color.BLACK, Color.WHITE}) {
            packages().setApplicationIcon("alpha.app", new ColorDrawable(color));
            startFirewall();
            assertEquals(color, colorOfIcon(11));

            Global.setFirewallState(false);
            ShadowLooper.idleMainLooper();
            assertShield(R.drawable.widget_shield_off, 11);
            assertSays("alpha.app", "alpha.app: The firewall is OFF", 11);
            assertNotEquals(color, colorOfIcon(11));
            for (int part : new int[]{Color.red(colorOfIcon(11)), Color.green(colorOfIcon(11)), Color.blue(colorOfIcon(11))}) {
                assertTrue(part >= Color.red(app.getColor(R.color.off_dark)));
                assertTrue(part <= Color.blue(app.getColor(R.color.off_light)));
            }
        }
    }

    /** A tap by accident. */
    @Test
    public void widgetChangesNothingUnlessTheUserConfirmsIt() {
        installAllowed("alpha.app", ALPHA);
        addWidget(11);
        configureWidget(11, ALPHA);
        addWidget(33, Widget1Provider.class);
        startFirewall();

        Activity screen = tapWidget(11);
        latestDialog().cancel();
        ShadowLooper.idleMainLooper();
        assertTrue(screen.isFinishing());

        tapWidget(11);
        press(AlertDialog.BUTTON_NEGATIVE); // it is allowed already

        screen = tapWidget(11);
        AlertDialog old = latestDialog();
        ((ActivityConfirm) screen).onStop(); // the user went to another screen
        ShadowLooper.idleMainLooper();
        assertFalse(old.isShowing());
        assertTrue(screen.isFinishing());

        tapWidget(33);
        press(AlertDialog.BUTTON_NEGATIVE);

        assertEquals(Rules.ALLOWED, Rules.get(ALPHA));
        assertTrue(Global.getFirewallState());
        assertNull(nextCommand());
    }

    @Test
    public void widgetTurnsTheFirewallOnAndOff() {
        addWidget(33, Widget1Provider.class);
        Global.updateMyWidgets();
        ShadowLooper.idleMainLooper();
        assertEquals(R.drawable.widget_off, shadowOf(image(33, R.id.widget_icon)).getCreatedFromResId());
        assertSays("Eclusa Firewall", "The firewall is OFF", 33);

        tapWidget(33);
        assertEquals(app.getString(R.string.enable_firewall_message), message(latestDialog()));
        assertEquals("Enable", latestDialog().getButton(AlertDialog.BUTTON_POSITIVE).getText());
        assertNull(nextCommand());
        press(AlertDialog.BUTTON_POSITIVE);
        assertEquals(Global.FIREWALL_WIDGET, nextCommand());

        startFirewall();
        assertEquals(R.mipmap.ic_launcher, shadowOf(image(33, R.id.widget_icon)).getCreatedFromResId());
        assertSays("Eclusa Firewall", "The firewall is ON", 33);
        assertShield(0, 33); // its icon is the shield
        tapWidget(33);
        assertEquals(app.getString(R.string.disable_firewall_message), message(latestDialog()));
        assertEquals("Disable", latestDialog().getButton(AlertDialog.BUTTON_POSITIVE).getText());
        assertNull(nextCommand());
        press(AlertDialog.BUTTON_POSITIVE);
        assertEquals(Global.FIREWALL_STOP, nextCommand());
    }

    /** Then no app is blocked, whatever its rule says. */
    @Test
    public void widgetOfAnAppOpensTheAppWhileTheFirewallIsOff() {
        installBlocked("alpha.app", ALPHA);
        addWidget(11);
        configureWidget(11, ALPHA);

        tapWidget(11);

        assertOpened(ActivityMain.class);
        assertTrue(Rules.isBlocked(Rules.get(ALPHA)));
    }

    /** Android restored it from another phone. It must not ask about the firewall. */
    @Test
    public void widgetWithoutAnAppAsksForOne() {
        addWidget(11);
        Global.updateMyWidgets();
        startFirewall();
        assertShield(0, 11);
        assertSays("Select App", "Select App", 11);

        tapWidget(11);

        assertEquals(11, assertOpened(Widget2Configure.class).getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0));
    }

    @Test
    public void widgetOfAnUninstalledAppAsksForAnother() {
        installAllowed("alpha.app", ALPHA);
        addWidget(11);
        configureWidget(11, ALPHA);
        uninstall("alpha.app");
        Global.updateMyWidgets();
        ShadowLooper.idleMainLooper();
        assertShield(0, 11);

        tapWidget(11);

        assertEquals(11, assertOpened(Widget2Configure.class).getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0));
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

    /** The new ID of a widget can be the old one of another. */
    @Test
    public void widgetsOfABackupKeepTheirApps() {
        install("alpha.app", ALPHA, "Alpha");
        install("beta.app", BETA, "Beta");
        Global.getAppList();
        Rules.setWidget(5, ALPHA); // on the old phone
        Rules.setWidget(6, BETA);
        addWidget(6);
        addWidget(7);
        addWidget(8, Widget1Provider.class);

        new Widget2Provider().onReceive(app, new Intent(AppWidgetManager.ACTION_APPWIDGET_RESTORED)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_OLD_IDS, new int[]{5, 6})
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, new int[]{6, 7}));
        new Widget1Provider().onReceive(app, new Intent(AppWidgetManager.ACTION_APPWIDGET_RESTORED)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_OLD_IDS, new int[]{7})
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, new int[]{8}));

        assertNull(Rules.getWidgetPackage(5));
        assertEquals("Alpha", nameOf(6));
        assertEquals("Beta", nameOf(7));
        assertEquals("Eclusa Firewall", nameOf(8));
        for (int id = 6; id <= 8; id++) { // or else the home screen asks the user to set them up
            assertTrue(AppWidgetManager.getInstance(app).getAppWidgetOptions(id).getBoolean(
                    AppWidgetManager.OPTION_APPWIDGET_RESTORE_COMPLETED));
        }
    }

    private String nameOf(int widget) {
        return ((TextView) widgets().getViewFor(widget).findViewById(R.id.widget_name)).getText().toString();
    }

    /** Other apps can open that screen. */
    @Test
    public void nothingToConfigureWithoutAWidgetOfAnApp() {
        addWidget(33, Widget1Provider.class);
        assertTrue(Robolectric.buildActivity(Widget2Configure.class).create().get().isFinishing());
        for (int id : new int[]{33, 44}) { // another one of ours, and none of ours
            Intent intent = new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            assertTrue(Robolectric.buildActivity(Widget2Configure.class, intent).create().get().isFinishing());
        }
    }

    /** They share a UID, so they have one rule, and the user chose them by the name in the list. */
    @Test
    public void widgetOfAGroupLooksAsInTheList() {
        install("a.google.framework", PUSH, "Framework");
        install(PUSH_SERVICE, PUSH, "Google Play services");
        for (String packageName : new String[]{"a.google.framework", PUSH_SERVICE}) {
            packages().getInternalMutablePackageInfo(packageName).applicationInfo.flags |= ApplicationInfo.FLAG_SYSTEM;
        }
        packages().setApplicationIcon(PUSH_SERVICE, new ColorDrawable(Color.RED));
        install("alpha.app", ALPHA, "Alpha");
        install("beta.app", ALPHA, "Beta");
        Global.getAppList();
        toggle(PUSH); // the user allows them
        toggle(ALPHA);
        addWidget(11);
        addWidget(22);
        Rules.setWidget(11, PUSH);
        Rules.setWidget(22, ALPHA);
        startFirewall();
        Global.updateMyWidgets();

        for (int i = 0; i < 2; i++) { // also in a process that has yet to scan
            ShadowLooper.idleMainLooper();
            assertSays("Google Play services", "Google Play services: Allowed", 11);
            assertEquals(1, ((BitmapDrawable) image(11, R.id.widget_icon)).getBitmap().getWidth()); // its own icon
            assertSays("_Apps (UID " + ALPHA + ")", "_Apps (UID " + ALPHA + "): Allowed", 22);
            tapWidget(22);
            assertEquals("_Apps (UID " + ALPHA + ")", shadowOf(latestDialog()).getTitle());
            latestDialog().cancel();
            ShadowLooper.idleMainLooper();

            Global.appListFW.clear();
            Global.updateMyWidgets();
        }
    }

    /** Hundreds of them stay in memory while the screen is open. */
    @Test
    public void iconsInTheListAreNotBiggerThanItShowsAndOnlyLoadOnce() {
        installAllowed("alpha.app", ALPHA);
        packages().setApplicationIcon("alpha.app", new BitmapDrawable(app.getResources(),
                Bitmap.createBitmap(1000, 1000, Bitmap.Config.ARGB_8888)));
        ActivityMain screen = mainScreen();
        Bitmap icon = iconInTheList(screen);
        assertEquals((int) (48 * app.getResources().getDisplayMetrics().density), icon.getWidth());

        Global.getAppList();
        ShadowLooper.idleMainLooper();
        assertSame(icon, iconInTheList(screen));

        packages().getInternalMutablePackageInfo("alpha.app").lastUpdateTime = 12345; // it was upgraded
        packages().setApplicationIcon("alpha.app", new ColorDrawable(Color.RED));
        Global.getAppList();
        ShadowLooper.idleMainLooper();
        assertEquals(1, iconInTheList(screen).getWidth());
    }

    private Bitmap iconInTheList(ActivityMain screen) {
        ImageView icon = row(screen, ALPHA).findViewById(R.id.activity_main_row_app_icon);
        return ((BitmapDrawable) icon.getDrawable()).getBitmap();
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
        Global.scanning = true;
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

        Global.scanning = false;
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
        startFirewall();
        assertShield(R.drawable.widget_shield_on, 11);

        choose(mainScreen(), R.id.action_apps_toggle);
        press(AlertDialog.BUTTON_POSITIVE);

        assertEquals(Rules.BLOCKED, Rules.get(ALPHA));
        assertShield(R.drawable.widget_shield_off, 11);
    }

    private int colorOfName(int id) {
        TextView name = widgets().getViewFor(id).findViewById(R.id.widget_name);
        TextPaint paint = new TextPaint();
        ((Spanned) name.getText()).getSpans(0, 1, TextAppearanceSpan.class)[0].updateDrawState(paint);
        return paint.getColor();
    }

    /** As the names of the apps around it. */
    @Test
    @Config(shadows = ShadowWallpaper.class)
    public void nameInAWidgetCanBeReadOnAnyWallpaper() {
        ShadowWallpaper.hints = 0;
        app.onCreate();
        addWidget(33, Widget1Provider.class);
        Global.updateMyWidgets();
        ShadowLooper.idleMainLooper();
        assertEquals(Color.WHITE, colorOfName(33));

        ShadowWallpaper.hints = WallpaperColors.HINT_SUPPORTS_DARK_TEXT;
        ShadowWallpaper.changed();
        ShadowLooper.idleMainLooper();
        assertEquals(0, Color.red(colorOfName(33)));

        ShadowWallpaper.hints = null; // Android does not know
        ShadowWallpaper.changed();
        ShadowLooper.idleMainLooper();
        assertEquals(Color.WHITE, colorOfName(33));
    }

    /** The wallpaper of the phone. Robolectric has none. */
    @Implements(WallpaperManager.class)
    public static class ShadowWallpaper {
        static Integer hints;
        private static WallpaperManager.OnColorsChangedListener listener;

        static void changed() {
            listener.onColorsChanged(null, WallpaperManager.FLAG_SYSTEM);
        }

        @Implementation
        protected WallpaperColors getWallpaperColors(int which) {
            Color gray = Color.valueOf(Color.GRAY);
            return (hints == null) ? null : new WallpaperColors(gray, null, null, hints);
        }

        @Implementation
        protected void addOnColorsChangedListener(WallpaperManager.OnColorsChangedListener added, Handler handler) {
            listener = added;
        }
    }

    /** The home screen of Android chooses this, by the size of the widget. */
    private RemoteViews forCell(RemoteViews views, int[] cell) {
        return ReflectionHelpers.callInstanceMethod(views, "getRemoteViewsToApply",
                ReflectionHelpers.ClassParameter.from(Context.class, app),
                ReflectionHelpers.ClassParameter.from(SizeF.class, new SizeF(cell[0], cell[1])));
    }

    /** The shield is on the right corner at the bottom, and covers a quarter of the icon. The size is in pixels = dp here. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // so that texts have a real size
    public void widgetFitsInACellOfAnyShape() {
        installAllowed("alpha.app", ALPHA);
        Rules.setWidget(11, ALPHA);
        packages().setApplicationIcon("alpha.app", app.getDrawable(R.drawable.ic_app));
        for (int[] cell : new int[][]{{70, 100}, {200, 100}, {70, 200}, {40, 100}, {70, 60}, {70, 45}, {300, 300}}) {
            ViewGroup widget = (ViewGroup) forCell(new Widget2Provider().draw(app, 11), cell).apply(app, null);
            widget.measure(View.MeasureSpec.makeMeasureSpec(cell[0], View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(cell[1], View.MeasureSpec.EXACTLY));
            widget.layout(0, 0, cell[0], cell[1]);
            String size = cell[0] + "x" + cell[1];
            TextView name = widget.findViewById(R.id.widget_name);
            assertEquals(size, cell[1] < 78 ? 1 : 2, name.getMaxLines());
            assertTrue(size, name.getHeight() >= name.getLineHeight() * name.getMaxLines());

            RectF icon = drawnAt(widget, R.id.widget_icon);
            RectF shield = drawnAt(widget, R.id.widget_shield);
            assertEquals(size, icon.right, shield.right, 1);
            assertEquals(size, icon.bottom, shield.bottom, 1);
            assertEquals(size, icon.width(), shield.width(), 1); // its own left and upper half is empty
            assertEquals(size, icon.width(), icon.height(), 1);
            assertTrue(size, icon.width() <= 64 && icon.width() >= Math.min(64, Math.min(cell[0], cell[1] - 34)) - 1);
            assertTrue(size, new RectF(0, 0, cell[0], cell[1]).contains(icon));
        }
    }

    /** Where the drawing of an image ends up in its widget */
    private static RectF drawnAt(ViewGroup widget, int id) {
        ImageView image = widget.findViewById(id);
        RectF at = new RectF(image.getDrawable().getBounds());
        image.getImageMatrix().mapRect(at);
        Rect corner = new Rect();
        widget.offsetDescendantRectToMyCoords(image, corner);
        at.offset(corner.left, corner.top);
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
            if (((AppInfo) list.getItemAtPosition(i)).uid == uid) {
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

    /** The question says that it silences every app, and it is the only one. */
    @Test
    public void widgetOfThePushServiceSaysWhatBlockingItDoes() {
        installPushService(ApplicationInfo.FLAG_SYSTEM);
        addWidget(11);
        Global.getAppList();
        Rules.setWidget(11, PUSH);
        startFirewall();
        assertAllowed(PUSH, false); // it was new

        tapWidget(11);
        assertEquals(app.getString(R.string.widget_allow), message(latestDialog()));
        press(AlertDialog.BUTTON_NEGATIVE);
        assertAllowed(PUSH, true);

        for (int button : new int[]{AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_POSITIVE}) {
            tapWidget(11);
            assertEquals(app.getString(R.string.push_service_block, "Google Play services"), message(latestDialog()));
            assertAllowed(PUSH, true);
            press(button);
            assertEquals(1, ShadowDialog.getShownDialogs().size());
        }
        assertAllowed(PUSH, false);
    }

    /** Android has to ask too. One question of ours is enough. */
    @Test
    public void widgetOpensTheAppIfTheUserHasToAgreeFirst() {
        ShadowVpnService.setPrepareResult(new Intent("consent"));
        addWidget(33, Widget1Provider.class);
        Global.updateMyWidgets();
        ShadowLooper.idleMainLooper();

        tapWidget(33);

        assertOpened(ActivityMain.class);
        assertNull(nextCommand());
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

    private List<String> packagesShown(ActivityMain screen, int uid) {
        ViewGroup details = row(screen, uid).findViewById(R.id.activity_main_row_app_expand);
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < details.getChildCount(); i++) {
            TextView text = (TextView) details.getChildAt(i);
            if (text.getText().toString().startsWith("(")) {
                texts.add(text.getText().toString());
                assertTrue(text.getMaxLines() > 1 || text.getText().toString().startsWith("(+")); // a long one is not cut
            }
        }
        return texts;
    }

    /** Whether the user looks for its name or for its package. */
    @Test
    public void searchShowsThePackagesOfWhatItFinds() {
        install("org.example.fox", ALPHA, "Browser");
        install("com.other", BETA, "Example Mail");
        ActivityMain screen = mainScreen();
        ListView list = screen.findViewById(R.id.listViewApps);
        assertEquals(Collections.emptyList(), packagesShown(screen, ALPHA));
        screen.findViewById(R.id.activity_main_filter_icon).performClick();

        for (String text : new String[]{"brow", "Fox", "org.example"}) {
            type(screen, text);
            assertEquals(text, 1, list.getCount());
            assertEquals(text, Collections.singletonList("(org.example.fox)"), packagesShown(screen, ALPHA));
        }
        type(screen, "example"); // the package of one, and the name of the other
        assertEquals(Collections.singletonList("(org.example.fox)"), packagesShown(screen, ALPHA));
        assertEquals(Collections.singletonList("(com.other)"), packagesShown(screen, BETA));

        row(screen, ALPHA).findViewById(R.id.activity_main_row_app_icon).performClick();
        assertEquals(Collections.emptyList(), packagesShown(screen, ALPHA));
        assertEquals(Collections.singletonList("(com.other)"), packagesShown(screen, BETA));

        install("example.new", PUSH, "New");
        Global.getAppList(); // a scan during the search
        ShadowLooper.idleMainLooper();
        assertEquals(Collections.singletonList("(example.new)"), packagesShown(screen, PUSH));

        type(screen, "");
        assertEquals(3, list.getCount());
        assertEquals(Collections.emptyList(), packagesShown(screen, ALPHA));
        assertEquals(Collections.emptyList(), packagesShown(screen, BETA));
    }

    /** A hundred of them can share a UID. But the rule is for all, so it says how many there are. */
    @Test
    public void searchShowsOnlyWhatItFindsOfAGroup() {
        for (int i = 10; i < 50; i++) {
            install("com.phone.part" + i, 1000, "Module " + i);
        }
        ActivityMain screen = mainScreen();
        tapMenu(screen, R.id.action_apps_system);
        ListView list = screen.findViewById(R.id.listViewApps);
        screen.findViewById(R.id.activity_main_filter_icon).performClick();

        for (String text : new String[]{"part12", "module 12"}) {
            type(screen, text);
            assertEquals(text, 1, list.getCount());
            assertEquals(text, Arrays.asList("(com.phone.part12)", "(+39)"), packagesShown(screen, 1000));
            assertEquals("Module 12", ((TextView) ((ViewGroup) row(screen, 1000).findViewById(
                    R.id.activity_main_row_app_expand)).getChildAt(0)).getText().toString());
        }
        for (String text : new String[]{"com.phone", "uid 1000"}) { // all of them, and the name of the group
            type(screen, text);
            assertEquals(text, 40, packagesShown(screen, 1000).size());
        }

        type(screen, "");
        row(screen, 1000).findViewById(R.id.activity_main_row_app_icon).performClick();
        assertEquals(40, packagesShown(screen, 1000).size());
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
        assertEquals(BETA, ((AppInfo) list.getItemAtPosition(0)).uid);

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

    /** And only the first time one more, about the Always-on VPN. */
    @Test
    public void startOfTheFirewallAsksOneQuestion() {
        ActivityMain screen = mainScreen();
        ShadowLooper.idleMainLooper();
        ShadowDialog.reset();

        screen.findViewById(R.id.activity_main_firewall_icon).performClick();
        assertEquals(app.getString(R.string.enable_firewall_message), message(latestDialog()));
        press(AlertDialog.BUTTON_POSITIVE);

        assertEquals(Global.FIREWALL_START, nextCommand());
        assertEquals(1, ShadowDialog.getShownDialogs().size());
        Global.setFirewallState(true);
        ShadowLooper.idleMainLooper();
        assertEquals(app.getString(R.string.always_on_info), message(latestDialog()));
        assertEquals(2, ShadowDialog.getShownDialogs().size());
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
                apps.setApps(Collections.singletonList(info), AppInfo.SORT_NAME);
                List<String> log = Collections.singletonList("Block App: " + find[1]);

                apps.search(find[2]);
                assertEquals(find[2], 1, apps.getCount());
                assertEquals(log, LogAdapter.find(log, find[2]));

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

        new AppInfoAdapter(app, tapped -> {}).setApps(apps, AppInfo.SORT_NAME);

        StringBuilder sorted = new StringBuilder();
        apps.forEach(app -> sorted.append(app.name).append(' '));
        assertEquals("câmara Camera Correio Eclusa Énergie Zebra ", sorted.toString());
    }

    /** The user changes the language or taps a widget: a scan gives all the apps other names and rules. */
    @Test
    public void appsCanChangeWhileAListSortsThem() {
        for (int order = 0; order < 3; order++) {
            Random random = new Random(1);
            List<AppInfo> all = new ArrayList<>();
            List<AppInfo> apps = new ArrayList<AppInfo>() {
                @Override
                public void sort(Comparator<? super AppInfo> comparator) {
                    super.sort((a, b) -> {
                        AppInfo changed = all.get(random.nextInt(all.size()));
                        changed.name = "Z" + (999 - changed.uid);
                        changed.fw = Rules.ALLOWED + Rules.BLOCKED - changed.fw;
                        return comparator.compare(a, b);
                    });
                }
            };
            for (int uid = 100; uid < 500; uid++) {
                AppInfo info = new AppInfo(uid);
                info.name = "A" + uid;
                info.fw = (uid < 300) ? Rules.ALLOWED : Rules.BLOCKED;
                all.add(info);
            }
            apps.addAll(all);
            Collections.shuffle(apps, random);
            AppInfoAdapter adapter = new AppInfoAdapter(app, tapped -> {});

            adapter.setApps(apps, order);

            List<Integer> sorted = new ArrayList<>();
            apps.forEach(info -> sorted.add(info.uid));
            List<Integer> expected = new ArrayList<>();
            all.forEach(info -> expected.add(info.uid));
            if (order == AppInfo.SORT_BLOCKED) {
                Collections.rotate(expected, 200);
            }
            assertEquals(expected, sorted);

            // The names are other ones, so the next scan sorts them again
            all.forEach(info -> info.name = "Z" + (999 - info.uid));
            adapter.update(new ArrayList<>(all), AppInfo.SORT_NAME);
            assertEquals(499, adapter.getItem(0).uid);
        }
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
        assertEquals("Доступ до інтернету", app.getString(R.string.apps_header));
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
        assertFalse(Global.scanning);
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
        Global.scanning = true;
        ActivityMain screen = Robolectric.buildActivity(ActivityMain.class).setup().get();
        Global.scanning = false;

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
        waitForThread("ShareLog");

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

    @Test
    public void versionIsNextToTheTitle() throws Exception {
        String version = app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionName;
        assertTrue(version, version.matches("\\d+\\.\\d+"));
        assertEquals(version, text(mainScreen().getWindow().getDecorView(), R.id.activity_main_version));
        // That one asks for an app, and has another title
        assertEquals("", text(screen(Widget2Configure.class).getWindow().getDecorView(), R.id.activity_main_version));
    }

    private String header(Activity screen) {
        ShadowLooper.idleMainLooper();
        return text(screen.getWindow().getDecorView(), R.id.activity_main_apps_header);
    }

    private ActivityMain mainScreenOn() {
        prefs.edit().putBoolean("settingsAlwaysOnAsked", true).commit();
        Global.setFirewallState(true);
        return mainScreen();
    }

    @Test
    public void headerCountsTheAppsWithInternetAccess() {
        installPushService(ApplicationInfo.FLAG_SYSTEM); // three packages, but one app in the list
        installAllowed("alpha.app", ALPHA);
        installAllowed("beta.app", BETA);
        choose(PUSH);
        ActivityMain screen = mainScreenOn();
        assertEquals("Internet access (2)", header(screen));

        tap(screen, ALPHA);
        assertEquals("Internet access (1)", header(screen));

        // What the user looks for does not change who has access
        screen.findViewById(R.id.activity_main_filter_icon).performClick();
        type(screen, "alpha");
        assertEquals(Collections.singletonList("alpha.app"), listed(screen));
        assertEquals("Internet access (1)", header(screen));

        tapMenu(screen, R.id.action_apps_system);
        assertEquals("Internet access (1)", header(screen));
        tapYes(screen, PUSH, true);
        assertEquals("Internet access (0)", header(screen));

        tapMenu(screen, R.id.action_apps_system);
        choose(screen, R.id.action_apps_toggle);
        press(AlertDialog.BUTTON_NEUTRAL);
        assertEquals("Internet access (2)", header(screen));
    }

    /** Then nothing is blocked, whatever the rules say. */
    @Test
    public void headerCountsEveryAppWhileTheFirewallIsOff() {
        installPushService(ApplicationInfo.FLAG_SYSTEM); // new, so blocked
        installAllowed("alpha.app", ALPHA);
        installBlocked("beta.app", BETA);
        ActivityMain screen = mainScreenOn();
        assertEquals("Internet access (1)", header(screen));

        Global.setFirewallState(false);
        assertEquals("Internet access (2)", header(screen));
        tapMenu(screen, R.id.action_apps_system);
        assertEquals("Internet access (1)", header(screen));

        Global.setFirewallState(true);
        assertEquals("Internet access (0)", header(screen));
        tapMenu(screen, R.id.action_apps_system);
        assertEquals("Internet access (1)", header(screen));
    }

    /** Nobody should read that no app has access, only because we do not know them yet. */
    @Test
    public void headerDoesNotCountBeforeTheFirstScan() {
        Global.scanning = true;
        Activity screen = screen(ActivityMain.class);
        assertEquals("Internet access", header(screen));
        Global.scanning = false;
    }

    /** The user finds another rule when they come back: a widget changed it, or there is a new app. */
    @Test
    public void headerCountsAgainAfterAScan() {
        installAllowed("alpha.app", ALPHA);
        ActivityMain screen = mainScreenOn();
        assertEquals("Internet access (1)", header(screen));

        Global.setBlocksNewApps(false);
        install("beta.app", BETA, "Beta");
        Global.getAppList();
        assertEquals("Internet access (2)", header(screen));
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
