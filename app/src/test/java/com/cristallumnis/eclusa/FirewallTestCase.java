package com.cristallumnis.eclusa;

import android.app.Activity;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.provider.Settings;

import androidx.core.content.FileProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowNotificationManager;
import org.robolectric.shadows.ShadowPackageManager;
import org.robolectric.shadows.ShadowVpnService;
import org.robolectric.util.ReflectionHelpers;

import java.util.Collections;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {34, 35, 36, 37}, shadows = {ShadowVpnBuilder.class, ShadowFirewall.class})
public abstract class FirewallTestCase {

    Application app;
    SharedPreferences prefs;

    @Before
    public void setUp() throws Exception {
        app = RuntimeEnvironment.getApplication();
        prefs = Global.prefs();
        ShadowVpnService.setPrepareResult(null); // the user lets us be the VPN
        ShadowFirewall.alwaysOn = false;
        // Android grants an app the permissions it defines itself, but Robolectric does not
        ((ShadowApplication) Shadow.extract(app)).grantPermissions(
                app.getPackageName() + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION");
        ReflectionHelpers.<Map<?, ?>>getStaticField(FileProvider.class, "sCache").clear(); // the folders of another test
        waitForAppList(); // Global.onCreate() starts one
        newProcess();
        drainStartedServices();
    }

    @After
    public void tearDown() throws Exception {
        waitForAppList();
        Global.appListState = 0;
    }

    /** What is left after Android kills the app: preferences, but nothing held in memory. */
    void newProcess() {
        Global.appListFW.clear();
        Global.setFirewallState(false);
        ServiceFW.vpnInterface = null;
        ReflectionHelpers.setStaticField(ServiceFW.class, "unattended", false);
        ShadowVpnBuilder.reset();
        ShadowLooper.idleMainLooper();
    }

    /** Android starts the app after an upgrade or a restore. */
    void startApp() {
        newProcess();
        Global.appListState = 0;
        app.onCreate();
        waitForAppList();
    }

    /** The user taps "Force stop", and opens the app later. Android does not tell us that, but marks our app. */
    void openAfterForceStop() {
        app.getApplicationInfo().flags |= ApplicationInfo.FLAG_STOPPED;
        try {
            startApp();
        } finally {
            app.getApplicationInfo().flags &= ~ApplicationInfo.FLAG_STOPPED;
        }
    }

    Notification notification(int id) {
        return ((ShadowNotificationManager) Shadow.extract(app.getSystemService(NotificationManager.class))).getNotification(id);
    }

    String notificationText(int id) {
        return notification(id).extras.getString(Notification.EXTRA_TEXT);
    }

    /**
     * Waits for every scan in the background, also if it has yet to begin.
     *
     * A scan can start the next one and end while we look, and then we see neither. The next one
     * does not start another while we wait here, so look until there was none twice in a row.
     */
    void waitForAppList() {
        for (int none = 0; none < 2; none++) {
            for (Thread thread : Thread.getAllStackTraces().keySet()) {
                if (thread.getName().equals("AppList")) {
                    try {
                        thread.join();
                    } catch (InterruptedException e) {
                        throw new AssertionError(e);
                    }
                    none = -1;
                }
            }
        }
    }

    void install(String packageName, int uid, String label) {
        PackageInfo info = new PackageInfo();
        info.packageName = packageName;
        info.requestedPermissions = new String[]{android.Manifest.permission.INTERNET};
        info.applicationInfo = new ApplicationInfo();
        info.applicationInfo.packageName = packageName;
        info.applicationInfo.uid = uid;
        info.applicationInfo.nonLocalizedLabel = label;
        info.applicationInfo.enabled = true;
        packages().installPackage(info);
    }

    ShadowPackageManager packages() {
        return Shadow.extract(app.getPackageManager());
    }

    /** What Android tells every running app when an app is installed or upgraded. */
    void packageAdded(String packageName, boolean upgraded) {
        app.sendBroadcast(new Intent(Intent.ACTION_PACKAGE_ADDED, Uri.parse("package:" + packageName))
                .putExtra(Intent.EXTRA_REPLACING, upgraded));
        ShadowLooper.idleMainLooper();
    }

    void packageAdded(String packageName) {
        packageAdded(packageName, false);
    }

    void uninstall(String packageName) {
        packages().removePackage(packageName);
    }

    /** And Android tells every running app. */
    void packageRemoved(String packageName, boolean upgraded) {
        app.sendBroadcast(new Intent(Intent.ACTION_PACKAGE_REMOVED, Uri.parse("package:" + packageName))
                .putExtra(Intent.EXTRA_REPLACING, upgraded));
        ShadowLooper.idleMainLooper();
    }

    /** The user sets a private DNS provider in Android, or none. */
    void privateDns(String provider) {
        ContentResolver android = app.getContentResolver();
        Settings.Global.putString(android, "private_dns_mode", provider == null ? "opportunistic" : "hostname");
        if (provider != null) { // Android keeps the old name
            Settings.Global.putString(android, "private_dns_specifier", provider);
        }
    }

    /** The user blocks an app, or allows it if it was blocked. */
    void choose(int uid) {
        Global.setApps(Collections.singletonList(uid), Rules.isBlocked(Rules.get(uid)) ? Rules.ALLOWED : Rules.BLOCKED);
    }

    void toggle(int uid) {
        choose(uid);
        drainStartedServices();
    }

    void installBlocked(String packageName, int uid) {
        install(packageName, uid, true);
    }

    void installAllowed(String packageName, int uid) {
        install(packageName, uid, false);
    }

    private void install(String packageName, int uid, boolean block) {
        install(packageName, uid, packageName);
        Global.getAppList();
        if ((Rules.get(uid) >= Rules.BLOCKED) != block) {
            toggle(uid);
        }
    }

    Activity screen(Class<? extends Activity> screen) {
        return Robolectric.buildActivity(screen).setup().get();
    }

    ServiceFW service() {
        return Robolectric.buildService(ServiceFW.class).create().get();
    }

    void send(ServiceFW service, String command) {
        service.onStartCommand(new Intent(app, ServiceFW.class).putExtra("command", command), 0, 1);
    }

    /** The command of the next service start the app asked for, or null. */
    String nextCommand() {
        ShadowLooper.idleMainLooper();
        ShadowApplication shadow = Shadow.extract(app);
        Intent intent;
        do {
            intent = shadow.getNextStartedService(); // also has the ones that were only bound
        } while (intent != null && !intent.hasExtra("command"));
        return intent == null ? null : intent.getStringExtra("command");
    }

    void drainStartedServices() {
        while (nextCommand() != null) {
        }
    }
}
