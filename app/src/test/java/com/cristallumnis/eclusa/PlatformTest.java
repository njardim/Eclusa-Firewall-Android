package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Insets;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.view.View;
import android.view.WindowInsets;

import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowAppWidgetManager;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowNotificationManager;
import org.robolectric.shadows.ShadowPendingIntent;
import org.robolectric.shadows.ShadowVpnService;

import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;

/** What Android demands from an app that targets a newer version. */
public class PlatformTest extends FirewallTestCase {

    private Activity screen(Class<? extends Activity> screen) {
        return Robolectric.buildActivity(screen).setup().get();
    }

    private Notification notification(int id) {
        ShadowNotificationManager notifications = Shadow.extract(app.getSystemService(NotificationManager.class));
        return notifications.getNotification(id);
    }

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
    @Config(sdk = 37)
    public void foregroundServiceHasTheTypeOfAVpn() throws Exception {
        ServiceInfo service = app.getPackageManager().getServiceInfo(new ComponentName(app, ServiceFW.class), 0);

        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED, service.getForegroundServiceType());
    }

    // ...and also without the consent of the user
    @Test
    public void noForegroundServiceWithoutConsent() {
        ShadowVpnService.setPrepareResult(new Intent());

        new Widget1Provider().onReceive(app, new Intent(app, Widget1Provider.class).setAction(Global.TOGGLE));
        ServiceFW.boot(app);

        assertNull(nextCommand());
        assertNotNull(notification(555));
    }

    @Test
    public void widgetStartsTheFirewallWithConsent() {
        new Widget1Provider().onReceive(app, new Intent(app, Widget1Provider.class).setAction(Global.TOGGLE));

        assertEquals(Global.FIREWALL_WIDGET, nextCommand());
        assertNull(notification(555));
    }

    // Android 12 throws an exception if we do not say so
    @Test
    public void otherAppsCannotChangeOurPendingIntents() {
        int id = 11;
        for (Class<?> widget : Arrays.asList(Widget1Provider.class, Widget2Provider.class)) {
            AppWidgetProviderInfo info = new AppWidgetProviderInfo();
            info.provider = new ComponentName(app, widget);
            info.initialLayout = R.layout.widget1_layout;
            ((ShadowAppWidgetManager) Shadow.extract(AppWidgetManager.getInstance(app))).addBoundWidget(id++, info);
        }
        installAllowed("alpha.app", 10300);
        Rules.setWidget(12, 10300);

        new Widget1Provider().updateGUI(app, 11, false);
        new Widget2Provider().updateGUI(app, 12);
        Global.notifyNewApps(Arrays.asList("New"));

        assertImmutable(tap(Widget1Provider.class, Global.TOGGLE, 11));
        assertImmutable(tap(Widget2Provider.class, Global.TOGGLEAPP, 12));
        assertImmutable(notification(200).contentIntent);
    }

    private PendingIntent tap(Class<?> widget, String action, int id) {
        return PendingIntent.getBroadcast(app, id, new Intent(app, widget).setAction(action),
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
    @Config(sdk = {33, 37})
    public void asksToShowNotifications() {
        ShadowActivity.PermissionsRequest request =
                ((ShadowActivity) Shadow.extract(screen(ActivityMain.class))).getLastRequestedPermission();

        assertEquals(Manifest.permission.POST_NOTIFICATIONS, request.requestedPermissions[0]);
    }

    @Test
    @Config(sdk = 32)
    public void doesNotAskForPermissionsThatDoNotExist() {
        assertNull(((ShadowActivity) Shadow.extract(screen(ActivityMain.class))).getLastRequestedPermission());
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

    // Android 17 rejects a widget with bigger images, which would crash us
    @Test
    public void hugeAppIconFitsInAWidget() {
        Bitmap huge = Bitmap.createBitmap(4000, 2000, Bitmap.Config.ARGB_8888);
        int max = (int) (108 * app.getResources().getDisplayMetrics().density);

        Bitmap icon = Global.drawableToBitmap(new BitmapDrawable(app.getResources(), huge));

        assertEquals(max, icon.getWidth());
        assertEquals(max / 2, icon.getHeight());
        assertEquals(1, Global.drawableToBitmap(new ColorDrawable(0)).getWidth());
    }

    // Another build of this app has another ID, and Android does not install two with one authority
    @Test
    public void sharesLogsUnderItsOwnName() {
        Logs.myLog("Test", 1);

        Logs.shareLogcat();

        Intent share = ((ShadowApplication) Shadow.extract(app)).getNextStartedActivity();
        Uri log = share.getParcelableExtra(Intent.EXTRA_STREAM);
        assertEquals(app.getPackageName() + ".fileprovider", log.getAuthority());
    }
}
