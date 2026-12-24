package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.SystemClock;
import android.provider.Settings;

import org.junit.Test;
import org.robolectric.shadows.ShadowVpnService;

import java.util.Arrays;
import java.util.List;

/**
 * When the phone starts, Android waits until Global.onCreate() returns before it starts the next app.
 * So everything that these tests check has to be true by then: no receiver or service has run yet.
 */
public class PhoneStartTest extends FirewallTestCase {

    private static final String EVIL = "evil.app";
    private static final String GOOD = "good.app";

    private void useFirewall() {
        installAllowed(GOOD, 10124);
        installBlocked(EVIL, 10123);
        send(service(), Global.FIREWALL_START);
    }

    private void restartPhone() {
        int boots = Settings.Global.getInt(app.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
        Settings.Global.putInt(app.getContentResolver(), Settings.Global.BOOT_COUNT, boots + 1);
        startApp();
    }

    private String commandAfter(String action) {
        drainStartedServices();
        new BroadcastReceiverBoot().onReceive(app, new Intent(action));
        return nextCommand();
    }

    @Test
    public void tunnelIsUpBeforeTheNextAppStarts() {
        useFirewall();

        restartPhone();

        assertEquals(1, ShadowVpnBuilder.established.size());
        assertTrue(ShadowVpnBuilder.last().allowed.contains(EVIL));
        assertFalse(ShadowVpnBuilder.last().allowed.contains(GOOD));
        assertTrue(Global.getFirewallState());
    }

    /** The tunnel only blocks once Android has applied its rules, which it does a moment later. */
    @Test
    public void nextAppWaitsForTheRulesOfTheTunnel() {
        useFirewall();
        long before = SystemClock.uptimeMillis();

        restartPhone();

        assertTrue(SystemClock.uptimeMillis() - before >= 1000);
    }

    /** Android has to put us in front of all the others. */
    @Test
    public void weAreFirstInLine() {
        List<ResolveInfo> receivers = app.getPackageManager().queryBroadcastReceivers(
                new Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED).setPackage(app.getPackageName()),
                PackageManager.GET_RESOLVED_FILTER);

        IntentFilter filter = receivers.get(0).filter;
        assertEquals(Integer.MAX_VALUE, filter.getPriority());
    }

    /** Without the service Android would not bring the firewall back if our process dies. */
    @Test
    public void serviceTakesTheTunnelOver() {
        useFirewall();
        restartPhone();

        assertEquals(Global.FIREWALL_BOOT, commandAfter(Intent.ACTION_LOCKED_BOOT_COMPLETED));
        ServiceFW service = service();
        send(service, Global.FIREWALL_BOOT);

        assertEquals(1, ShadowVpnBuilder.established.size()); // replacing it lets the apps out
        assertTrue(Global.getFirewallState());
        assertNull(commandAfter(Intent.ACTION_BOOT_COMPLETED));

        send(service, Global.FIREWALL_STOP);
        assertFalse(Global.getFirewallState());
        assertNull(ServiceFW.vpnInterface);
    }

    /** After a "Force stop" Android 14 does not tell us that the phone has started. */
    @Test
    public void serviceAlsoStartsWithAScreen() {
        for (Class<? extends Activity> screen : Arrays.asList(ActivityMain.class, Widget2Configure.class)) {
            useFirewall();
            restartPhone();
            drainStartedServices();

            screen(screen);

            assertEquals(Global.FIREWALL_BOOT, nextCommand());
        }
    }

    /** The widget was still gray, so the user meant to turn it on. */
    @Test
    public void tapOnTheWidgetThatStartsUsDoesNotTurnItOff() {
        useFirewall();
        restartPhone();
        drainStartedServices();

        new Widget1Provider().onReceive(app, new Intent(Global.TOGGLE));

        assertEquals(Global.FIREWALL_BOOT, nextCommand());
    }

    @Test
    public void staysOffIfTheUserTurnedItOff() {
        useFirewall();
        send(service(), Global.FIREWALL_STOP);

        restartPhone();

        assertTrue(ShadowVpnBuilder.established.isEmpty());
        assertFalse(Global.getFirewallState());
    }

    @Test
    public void staysOffWithoutFirewallOnBoot() {
        useFirewall();
        prefs.edit().putBoolean("settingsFirewallOnBoot", false).commit();

        restartPhone();

        assertTrue(ShadowVpnBuilder.established.isEmpty());
        assertNull(commandAfter(Intent.ACTION_LOCKED_BOOT_COMPLETED));
        assertFalse(Global.getFirewallState());
    }

    @Test
    public void staysOffWithoutConsent() {
        useFirewall();
        ShadowVpnService.setPrepareResult(new Intent());

        restartPhone();

        assertTrue(ShadowVpnBuilder.established.isEmpty());
        assertFalse(Global.getFirewallState());
    }

    /** Only when the phone starts: opening the app after a "Force stop" does not turn it on. */
    @Test
    public void doesNotStartWithEveryProcess() {
        useFirewall();
        restartPhone();

        startApp();

        assertTrue(ShadowVpnBuilder.established.isEmpty());
        assertFalse(Global.getFirewallState());
    }

    /** An app that crashes when the phone starts would not get another chance. */
    @Test
    public void triesAgainIfAndroidRefuses() {
        useFirewall();
        Settings.Global.putInt(app.getContentResolver(), Settings.Global.BOOT_COUNT, 7);
        newProcess();
        ShadowVpnBuilder.failure = new IllegalStateException("not yet");
        app.onCreate();
        waitForAppList();
        assertFalse(Global.getFirewallState());

        ShadowVpnBuilder.failure = null;
        assertEquals(Global.FIREWALL_BOOT, commandAfter(Intent.ACTION_LOCKED_BOOT_COMPLETED));
        send(service(), Global.FIREWALL_BOOT);

        assertTrue(Global.getFirewallState());
    }
}
