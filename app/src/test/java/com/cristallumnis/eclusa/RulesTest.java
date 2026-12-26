package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import org.junit.Test;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowApplicationPackageManager;

import java.util.List;

/** Rules belong to an app, not to a UID: Android gives the same UID to different apps. */
public class RulesTest extends FirewallTestCase {

    private static final int ALLOWED = 10;
    private static final int NEW = 40; // and blocked

    private int rule(int uid) {
        return Global.appListFW.get(uid).fw;
    }

    private void assertBlocked(int uid) {
        assertTrue("fw=" + rule(uid), rule(uid) >= 30);
    }

    private void assertNotBlocked(int uid) {
        assertTrue("fw=" + rule(uid), rule(uid) < 30);
    }

    @Test
    public void backupRestoredOnAnotherPhoneBlocksTheSameApp() throws Exception {
        installBlocked("spy.app", 10200);
        uninstall("spy.app");

        // Same preferences, other UIDs
        install("browser.app", 10200, "Browser");
        install("spy.app", 10123, "Spy");
        installedAt(5000);
        startApp();

        assertBlocked(10123);
        // It was on this phone already: like the first time, only what comes later is new
        assertNotBlocked(10200);

        install("late.app", 10201, "Late");
        startApp();
        assertBlocked(10201);
    }

    @Test
    public void blockSurvivesAReinstall() {
        installBlocked("spy.app", 10200);
        send(service(), Global.FIREWALL_START);
        uninstall("spy.app");
        Global.getAppList();
        drainStartedServices();

        install("spy.app", 10201, "Spy");
        Global.getAppList();

        assertBlocked(10201);
        // The tunnel only knows the UIDs that existed when it was created
        assertEquals(Global.FIREWALL_RESTART, nextCommand());
    }

    @Test
    public void allowedAppIsNewAgainAfterAReinstall() {
        installBlocked("chat.app", 10200);
        toggle(10200);
        assertEquals(ALLOWED, rule(10200));
        uninstall("chat.app");
        Global.getAppList();

        install("chat.app", 10201, "Chat");
        Global.getAppList();

        assertEquals(NEW, rule(10201));
    }

    /** Also before the next scan: it must not depend on how fast the user is. */
    @Test
    public void allowedAppIsNewAgainAfterAQuickReinstall() {
        installAllowed("chat.app", 10200);
        uninstall("chat.app");
        packageRemoved("chat.app", false);

        install("chat.app", 10201, "Chat");
        packageAdded("chat.app");
        waitForAppList();

        assertEquals(NEW, rule(10201));
    }

    /** The scan can find it before Android tells us about it. */
    @Test
    public void allowedAppIsNewAgainIfAScanWasFaster() {
        installAllowed("chat.app", 10200);
        uninstall("chat.app");
        install("chat.app", 10201, "Chat");
        Global.getAppList();

        packageRemoved("chat.app", false);
        packageAdded("chat.app");
        waitForAppList();

        assertEquals(NEW, rule(10201));
    }

    /** Android 15 and later can archive an app that is not used. Only who asks for those sees it. */
    @Implements(className = "android.app.ApplicationPackageManager", isInAndroidSdk = false)
    public static class ShadowArchive extends ShadowApplicationPackageManager {
        static String archived;
        static Runnable duringScan;

        @Implementation
        @Override
        public List<PackageInfo> getInstalledPackages(int flags) {
            List<PackageInfo> packages = super.getInstalledPackages(flags);
            if (duringScan != null) {
                duringScan.run();
                duringScan = null;
            }
            return packages;
        }

        @Implementation
        protected PackageInfo getPackageInfo(String packageName, PackageManager.PackageInfoFlags flags)
                throws PackageManager.NameNotFoundException {
            if (packageName.equals(archived) && ((flags.getValue() & PackageManager.MATCH_ARCHIVED_PACKAGES) != 0)) {
                PackageInfo info = new PackageInfo();
                info.packageName = packageName;
                return info;
            }
            return super.getPackageInfo(packageName, (Object) flags);
        }
    }

    @Test
    @Config(minSdk = 35, shadows = ShadowArchive.class)
    public void archivedAppKeepsItsRule() {
        installAllowed("chat.app", 10200);
        installAllowed("gone.app", 10201);
        try {
            uninstall("chat.app");
            ShadowArchive.archived = "chat.app";
            packageRemoved("chat.app", true); // Android says that something replaces it
            uninstall("gone.app");
            Global.getAppList();
            startApp();

            install("chat.app", 10200, "Chat");
            install("gone.app", 10201, "Gone");
        } finally {
            ShadowArchive.archived = null;
        }
        packageAdded("chat.app", true);
        waitForAppList();

        assertEquals(ALLOWED, rule(10200));
        assertEquals(NEW, rule(10201));

        // Uninstalled for good
        uninstall("chat.app");
        Global.getAppList();
        install("chat.app", 10200, "Chat");
        Global.getAppList();
        assertEquals(NEW, rule(10200));
    }

    /** The scan has a list without it, and then it is not archived anymore. */
    @Test
    @Config(minSdk = 35, shadows = ShadowArchive.class)
    public void archivedAppKeepsItsRuleIfItComesBackDuringAScan() {
        installAllowed("chat.app", 10200);
        uninstall("chat.app");
        ShadowArchive.archived = "chat.app";
        ShadowArchive.duringScan = () -> {
            ShadowArchive.archived = null;
            install("chat.app", 10200, "Chat");
        };

        Global.getAppList();
        assertNull(ShadowArchive.archived);
        packageAdded("chat.app", true);
        waitForAppList();

        assertEquals(ALLOWED, rule(10200));
    }

    @Test
    public void upgradeKeepsTheRule() {
        installAllowed("chat.app", 10200);
        installBlocked("spy.app", 10201);

        for (String packageName : new String[]{"chat.app", "spy.app"}) {
            packageRemoved(packageName, true);
            packageAdded(packageName, true);
        }
        waitForAppList();

        assertEquals(ALLOWED, rule(10200));
        assertBlocked(10201);
    }

    /** Android restores us in between other apps, and the user has made these choices already. */
    @Test
    public void restoredPhoneKeepsTheRulesOfAppsThatItHasYetToInstall() {
        installedAt(1000);
        startApp();
        installAllowed("chat.app", 10200);
        installBlocked("spy.app", 10201);
        uninstall("chat.app");
        uninstall("spy.app");

        installedAt(2000);
        startApp();
        startApp(); // it can take a while
        Global.getAppList();
        for (int uid : new int[]{10302, 10301}) {
            String packageName = (uid == 10301) ? "chat.app" : "spy.app";
            install(packageName, uid, packageName);
            Global.getAppList(); // can be faster than Android
            packageAdded(packageName);
            waitForAppList();
        }

        assertEquals(ALLOWED, rule(10301));
        assertBlocked(10302);

        // From now on it is an app like any other
        uninstall("chat.app");
        Global.getAppList();
        install("chat.app", 10303, "Chat");
        Global.getAppList();
        assertEquals(NEW, rule(10303));
    }

    /** A backup brings back that we asked, but Android has forgotten the answer. */
    @Test
    public void restoredPhoneSuggestsTheAlwaysOnVpnAgain() {
        installedAt(1000);
        startApp();
        prefs.edit().putBoolean("settingsAlwaysOnAsked", true).commit();
        startApp();
        assertTrue(prefs.contains("settingsAlwaysOnAsked"));

        installedAt(2000);
        startApp();

        assertFalse(prefs.contains("settingsAlwaysOnAsked"));
    }

    private void installedAt(long time) {
        packages().getInternalMutablePackageInfo(app.getPackageName()).firstInstallTime = time;
    }
}
