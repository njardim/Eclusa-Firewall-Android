package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.TextView;

import org.junit.Test;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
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
        Global.appListFW.values().forEach(Global::setKnown); // or the main screen shows them first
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

    /** The user can be faster than Android, which has yet to tell us that the phone has started. */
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

    /** The widget still said OFF, so the user meant to turn it on. Do not ask if they want to turn it off. */
    @Test
    public void tapOnTheWidgetThatStartsUsDoesNotTurnItOff() {
        useFirewall();
        restartPhone();
        drainStartedServices();
        ShadowDialog.reset();

        assertTrue(screen(ActivityConfirm.class).isFinishing());

        assertNull(ShadowDialog.getLatestDialog());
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

    /** Only when the phone starts. */
    @Test
    public void doesNotStartWithEveryProcess() {
        useFirewall();
        restartPhone();

        startApp();

        assertTrue(ShadowVpnBuilder.established.isEmpty());
        assertFalse(Global.getFirewallState());
    }

    /**
     * The user pauses the work apps and turns them on again. Android stops all of a profile for that, and then
     * tells its apps the same as when the phone starts. But the phone did not start, so we only know it from that.
     */
    @Test
    public void tunnelDoesNotWaitForTheServiceInAProfileThatStartsAgain() {
        useFirewall();
        restartPhone();
        startApp();
        assertFalse(Global.getFirewallState());

        assertEquals(Global.FIREWALL_BOOT, commandAfter(Intent.ACTION_LOCKED_BOOT_COMPLETED));

        assertTrue(Global.getFirewallState());
        assertTrue(ShadowVpnBuilder.last().allowed.contains(EVIL));
        send(service(), Global.FIREWALL_BOOT);
        assertEquals(1, ShadowVpnBuilder.established.size());
        assertNull(commandAfter(Intent.ACTION_BOOT_COMPLETED));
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

    // The firewall was on. Another app can be the VPN by now, and Android would let us take that back
    private void assertAsksFirst() {
        assertTrue(ShadowVpnBuilder.established.isEmpty());
        assertNull(commandAfter(Intent.ACTION_LOCKED_BOOT_COMPLETED)); // Android 15 also sends these when
        assertNull(commandAfter(Intent.ACTION_BOOT_COMPLETED));        // the user opens a stopped app
        assertEquals(app.getString(R.string.notify_firewall_lost), notificationText(Global.NOTIFICATION_PROBLEM));

        for (int i = 0; i < 2; i++) { // until there is an answer
            ShadowDialog.reset();
            screen(ActivityMain.class);
            ShadowLooper.idleMainLooper();
            assertNull(nextCommand());
            AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
            assertEquals(app.getString(R.string.enable_firewall_message),
                    ((TextView) dialog.findViewById(android.R.id.message)).getText().toString());
        }
    }

    @Test
    public void asksFirstAfterAForceStop() {
        useFirewall();

        openAfterForceStop();

        assertAsksFirst();
    }

    @Test
    public void asksFirstIfThePhoneStartedSinceTheForceStop() {
        useFirewall();
        int boots = Settings.Global.getInt(app.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
        Settings.Global.putInt(app.getContentResolver(), Settings.Global.BOOT_COUNT, boots + 1);

        openAfterForceStop();

        assertAsksFirst();
    }

    /** Another part of us can run before the user opens the main screen. */
    @Test
    public void asksFirstAlsoInALaterProcess() {
        useFirewall();
        openAfterForceStop();

        startApp();

        assertAsksFirst();
    }

    @Test
    public void answerToTheQuestionCounts() {
        for (int button : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE}) {
            boolean yes = button == AlertDialog.BUTTON_POSITIVE;
            useFirewall();
            openAfterForceStop();
            Activity screen = screen(ActivityMain.class);
            ShadowLooper.idleMainLooper();

            ((AlertDialog) ShadowDialog.getLatestDialog()).getButton(button).performClick();
            ShadowLooper.idleMainLooper();

            String command = nextCommand();
            assertEquals(yes ? Global.FIREWALL_START : null, command);
            if (yes) {
                send(service(), command);
            }
            assertFalse(Global.isAskFirst());
            screen.finish();
            restartPhone();
            assertEquals(yes, Global.getFirewallState());
        }
    }

    @Test
    public void doesNotAskIfTheFirewallWasOff() {
        useFirewall();
        send(service(), Global.FIREWALL_STOP);

        openAfterForceStop();
        screen(ActivityMain.class);
        ShadowLooper.idleMainLooper();

        assertNull(ShadowDialog.getLatestDialog());
    }

    /** Only the user can choose that, and then no other app can be the VPN. */
    @Test
    public void alwaysOnVpnComesBackAfterAForceStop() {
        useFirewall();
        openAfterForceStop();

        service().onStartCommand(new Intent("android.net.VpnService").setPackage(app.getPackageName()), 0, 1);

        assertTrue(Global.getFirewallState());
        assertFalse(Global.isAskFirst());
    }
}
