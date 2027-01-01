package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.Activity;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.content.res.TypedArray;
import android.content.res.XmlResourceParser;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.util.Xml;
import android.view.View;
import android.view.WindowInsets;
import android.widget.ImageView;
import android.widget.ListView;

import org.junit.Test;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowAppWidgetManager;
import org.robolectric.shadows.ShadowDrawable;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowPendingIntent;
import org.robolectric.shadows.ShadowVpnService;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;

/** What Android demands from an app that targets a newer version. */
public class PlatformTest extends FirewallTestCase {

    // All we ask for. Without INTERNET nothing we see can leave the phone, not even through a library
    @Test
    public void asksForNothingElse() throws Exception {
        String[] permissions = app.getPackageManager()
                .getPackageInfo(app.getPackageName(), PackageManager.GET_PERMISSIONS).requestedPermissions;

        assertEquals(new TreeSet<>(Arrays.asList(
                // Android 11 hides other apps, and we can only block the ones that we see
                Manifest.permission.QUERY_ALL_PACKAGES,
                Manifest.permission.FOREGROUND_SERVICE,
                "android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED",
                Manifest.permission.POST_NOTIFICATIONS,
                Manifest.permission.RECEIVE_BOOT_COMPLETED,
                // Our own, that androidx.core adds: other apps cannot send us broadcasts
                app.getPackageName() + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")),
                new TreeSet<>(Arrays.asList(permissions)));
    }

    // Android 14 throws an exception in startForeground() without this
    @Test
    public void foregroundServiceHasTheTypeOfAVpn() throws Exception {
        ServiceInfo service = app.getPackageManager().getServiceInfo(new ComponentName(app, ServiceFW.class), 0);

        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED, service.getForegroundServiceType());
    }

    // ...and also without the consent of the user
    @Test
    public void noForegroundServiceWithoutConsent() {
        ShadowVpnService.setPrepareResult(new Intent());

        ServiceFW.start(app, Global.FIREWALL_WIDGET);
        ServiceFW.boot(app);

        assertNull(nextCommand());
        assertNotNull(notification(555));
    }

    // Android 12 throws an exception if we do not say so
    @Test
    public void otherAppsCannotChangeOurPendingIntents() {
        int id = 11;
        for (Class<?> widget : Arrays.asList(Widget1Provider.class, Widget2Provider.class)) {
            AppWidgetProviderInfo info = new AppWidgetProviderInfo();
            info.provider = new ComponentName(app, widget);
            info.initialLayout = R.layout.widget;
            ((ShadowAppWidgetManager) Shadow.extract(AppWidgetManager.getInstance(app))).addBoundWidget(id++, info);
        }
        installAllowed("alpha.app", 10300);
        Rules.setWidget(12, 10300);

        new Widget1Provider().update(app, 11);
        new Widget2Provider().update(app, 12);
        Global.notifyNewApps(Arrays.asList("New"));

        assertImmutable(tap(11));
        assertImmutable(tap(12));
        assertImmutable(notification(200).contentIntent);
    }

    private PendingIntent tap(int widget) {
        return PendingIntent.getActivity(app, widget, new Intent(app, ActivityConfirm.class),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
    }

    private void assertImmutable(PendingIntent intent) {
        assertTrue(((ShadowPendingIntent) Shadow.extract(intent)).isImmutable());
    }

    // Android 14 only delivers these inside the app if they name it
    @Test
    public void internalBroadcastsStayInsideTheApp() {
        ShadowApplication shadow = Shadow.extract(app);
        int before = shadow.getBroadcastIntents().size();

        Global.setFirewallState(true);
        Global.updateMyWidgets();
        Global.getAppList();

        List<Intent> sent = shadow.getBroadcastIntents();
        assertTrue(sent.size() > before);
        for (Intent intent : sent.subList(before, sent.size())) {
            assertEquals(intent.toString(), app.getPackageName(), intent.getPackage());
        }
    }

    @Test
    public void screenHearsAboutTheFirewall() {
        Activity screen = screen(ActivityMain.class);
        View off = screen.findViewById(R.id.activity_main_firewall_message);
        assertEquals(View.VISIBLE, off.getVisibility());

        Global.setFirewallState(true);
        ShadowLooper.idleMainLooper();

        assertEquals(View.GONE, off.getVisibility());
    }

    @Test
    public void asksToShowNotifications() {
        ShadowActivity.PermissionsRequest request =
                ((ShadowActivity) Shadow.extract(screen(ActivityMain.class))).getLastRequestedPermission();

        assertEquals(Manifest.permission.POST_NOTIFICATIONS, request.requestedPermissions[0]);
    }

    @Test
    @Config(sdk = {35, 37})
    public void screensStayClearOfSystemBarsAndKeyboard() {
        for (Class<? extends Activity> screen : Arrays.asList(ActivityMain.class, ActivityLogs.class, Widget2Configure.class)) {
            View content = screen(screen).findViewById(android.R.id.content);

            content.dispatchApplyWindowInsets(new WindowInsets.Builder()
                    .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, 50, 0, 0))
                    .setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, 40))
                    .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, 300)).build());

            assertEquals(50, content.getPaddingTop());
            assertEquals(300, content.getPaddingBottom());
        }
    }

    private Bitmap iconOf(Drawable drawable) {
        packages().setApplicationIcon("some.app", drawable);
        return Global.getIcon(Global.getApp(10300), Global.ICON);
    }

    // Android rejects bigger images, in a list and since version 17 in a widget too. That would crash us
    @Test
    public void hugeAppIconIsMadeSmaller() {
        installAllowed("some.app", 10300);
        Bitmap huge = Bitmap.createBitmap(4000, 2000, Bitmap.Config.ARGB_8888);
        int max = (int) (108 * app.getResources().getDisplayMetrics().density);

        Bitmap icon = iconOf(new BitmapDrawable(app.getResources(), huge));

        assertEquals(max, icon.getWidth());
        assertEquals(max / 2, icon.getHeight());
        assertEquals(1, iconOf(new ColorDrawable(0)).getWidth());
    }

    // It says that it is small, but there is a huge image in it
    @Test
    public void appIconIsNeverShownAsItIs() {
        installAllowed("some.app", 10300);
        BitmapDrawable huge = new BitmapDrawable(app.getResources(), Bitmap.createBitmap(4000, 4000, Bitmap.Config.ARGB_8888)) {
            @Override
            public int getIntrinsicWidth() {
                return 48;
            }

            @Override
            public int getIntrinsicHeight() {
                return 48;
            }
        };
        packages().setApplicationIcon("some.app", huge);

        ListView list = screen(ActivityMain.class).findViewById(R.id.listViewApps);
        ImageView icon = list.getAdapter().getView(0, null, list).findViewById(R.id.activity_main_row_app_icon);

        assertEquals(48, ((BitmapDrawable) icon.getDrawable()).getBitmap().getWidth());
        assertEquals(48, Global.getIcon(Global.getApp(10300), Global.ICON).getWidth());
    }

    @Test
    public void appIconThatCannotBeDrawnIsReplaced() {
        installAllowed("some.app", 10300);
        for (Throwable problem : Arrays.asList(new OutOfMemoryError("Failed to allocate"), new IllegalStateException("Broken"))) {
            Bitmap icon = iconOf(new ColorDrawable(0) {
                @Override
                public void draw(Canvas canvas) {
                    if (problem instanceof Error) {
                        throw (Error) problem;
                    }
                    throw (RuntimeException) problem;
                }
            });

            assertEquals(Global.getIcon(null, Global.ICON).getWidth(), icon.getWidth());
            assertTrue(icon.getWidth() > 1);
        }
    }

    // Another build of this app has another ID, and Android does not install two with one authority
    @Test
    public void sharesLogsUnderItsOwnName() {
        Logs.share(); // there is no log of our own, but Android has one
        waitForThread("ShareLog");
        ShadowLooper.idleMainLooper();

        Intent share = ((ShadowApplication) Shadow.extract(app)).getNextStartedActivity();
        Uri log = share.getParcelableExtra(Intent.EXTRA_STREAM);
        assertEquals(app.getPackageName() + ".fileprovider", log.getAuthority());
    }

    // Android draws it in its own size, and enlarges that image. The 64dp are those of the layout
    @Test
    public void shieldsInWidgetsAreSharp() {
        for (int icon : new int[]{R.mipmap.ic_launcher, R.drawable.widget_off,
                R.drawable.widget_shield_on, R.drawable.widget_shield_off}) {
            assertTrue(app.getDrawable(icon).getIntrinsicWidth() >= 64 * app.getResources().getDisplayMetrics().density);
        }
    }

    // Only smaller: a quarter of the icon of an app, on its corner
    @Test
    public void shieldsInWidgetsAreOurIcons() {
        int[][] pairs = {{R.drawable.widget_shield_on, R.mipmap.ic_launcher}, {R.drawable.widget_shield_off, R.drawable.widget_off}};
        for (int[] pair : pairs) {
            LayerDrawable shield = (LayerDrawable) app.getDrawable(pair[0]);
            shield.setBounds(0, 0, 64, 64);
            assertEquals(1, shield.getNumberOfLayers());
            assertEquals(new Rect(32, 32, 64, 64), shield.getDrawable(0).getBounds());
            assertEquals(pair[1], ((ShadowDrawable) Shadow.extract(shield.getDrawable(0))).getCreatedFromResId());
        }
    }

    // Android 16 can show widgets there, and a tap on one does not ask for the PIN
    @Test
    public void widgetsStayOffTheLockScreen() {
        for (int widget : new int[]{R.xml.widget_1, R.xml.widget_2}) {
            TypedArray attributes = app.getResources().obtainAttributes(
                    Xml.asAttributeSet(tag(widget)), new int[]{android.R.attr.widgetCategory});

            assertEquals(AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
                    | AppWidgetProviderInfo.WIDGET_CATEGORY_NOT_KEYGUARD, attributes.getInt(0, 0));
        }
    }

    private XmlResourceParser tag(int xml) {
        XmlResourceParser parser = app.getResources().getXml(xml);
        try {
            while (parser.next() != XmlPullParser.START_TAG) {
                // the comment and so on
            }
        } catch (IOException | XmlPullParserException e) {
            throw new AssertionError(e);
        }
        return parser;
    }
}
