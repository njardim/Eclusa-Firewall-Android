package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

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
