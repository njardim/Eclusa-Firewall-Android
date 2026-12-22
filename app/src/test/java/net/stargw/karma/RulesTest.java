package net.stargw.karma;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.content.pm.PackageInfo;

import org.junit.Test;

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
        installTimes(5000, 5000);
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

    @Test
    public void upgradeKeepsRulesStoredByUid() throws Exception {
        install("spy.app", 10200, "Spy");
        install("chat.app", 10201, "Chat");
        storeRulesLikeV66();
        installTimes(1000, 2000);

        startApp();

        assertBlocked(10200);
        assertEquals(ALLOWED, rule(10201));
        assertFalse(prefs.contains("FW-10200"));
        assertFalse(prefs.contains("W-7"));

        // ...and the widget still points to its app
        new Widget2Provider().onReceive(app, new Intent(app, Widget2Provider.class).setAction(Global.TOGGLEAPP)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 7));
        assertEquals(ALLOWED, rule(10200));
    }

    @Test
    public void upgradeKeepsRulesFromBeforeV61() throws Exception {
        install("spy.app", 10200, "Spy");
        install("chat.app", 10201, "Chat");
        prefs.edit().clear().putBoolean("settingsFirstRun", false)
                .putBoolean("FW-10200", true).putBoolean("FW-10201", false).commit();
        installTimes(1000, 2000);

        startApp();

        assertBlocked(10200);
        assertEquals(ALLOWED, rule(10201));
    }

    @Test
    public void rulesByUidFromAnotherPhoneAreNotTrusted() throws Exception {
        install("browser.app", 10200, "Browser");
        storeRulesLikeV66();
        installTimes(1000, 1000); // never upgraded here, so they came from a backup

        startApp();

        assertNotBlocked(10200);
    }

    private void storeRulesLikeV66() {
        prefs.edit().clear().putBoolean("settingsFirstRun", false)
                .putInt("FW-10200", 30).putInt("FW-10201", 10).putInt("W-7", 10200).commit();
    }

    private void installTimes(long firstInstall, long lastUpdate) {
        PackageInfo karma = packages().getInternalMutablePackageInfo(app.getPackageName());
        karma.firstInstallTime = firstInstall;
        karma.lastUpdateTime = lastUpdate;
    }
}
