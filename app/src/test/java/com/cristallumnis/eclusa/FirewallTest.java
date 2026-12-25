package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;

import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowService;
import org.robolectric.shadows.ShadowVpnService;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

/** The firewall must stay on, and must not leak, whatever Android or other apps do to it. */
public class FirewallTest extends FirewallTestCase {

    private static final String EVIL = "evil.app";
    private static final String GOOD = "good.app";

    private ServiceFW startedFirewall() {
        installAllowed(GOOD, 10124);
        installBlocked(EVIL, 10123);
        ServiceFW service = service();
        send(service, Global.FIREWALL_START);
        return service;
    }

    private void assertBlocking() {
        assertTrue(ShadowVpnBuilder.last().allowed.contains(EVIL));
        assertTrue(ShadowVpnBuilder.last().allowed.contains(app.getPackageName()));
        assertFalse(ShadowVpnBuilder.last().allowed.contains(GOOD));
        assertTrue(Global.getFirewallState());
    }

    @Test
    public void onlyBlockedAppsEnterTheTunnel() {
        startedFirewall();

        assertBlocking();
    }

    @Test
    public void otherAppsCannotReachTheWidgets() throws Exception {
        for (Class<?> widget : new Class<?>[]{Widget1Provider.class, Widget2Provider.class}) {
            assertFalse(widget.getSimpleName(),
                    app.getPackageManager().getReceiverInfo(new ComponentName(app, widget), 0).exported);
        }
    }

    @Test
    public void dnsOfBlockedAppsStaysInTheTunnel() {
        startedFirewall();

        // The tunnel's own address: always local, even if the user excludes a subnet around it
        assertEquals(1, ShadowVpnBuilder.last().dns.size());
        assertTrue(ShadowVpnBuilder.last().addresses.containsAll(ShadowVpnBuilder.last().dns));
    }

    @Test
    public void alwaysOnVpnStartsTheFirewall() {
        startedFirewall();
        newProcess();

        // This is what Android sends: no extras
        service().onStartCommand(new Intent("android.net.VpnService").setPackage(app.getPackageName()), 0, 1);

        assertBlocking();
    }

    @Test
    public void firewallComesBackWhenAndroidRestartsTheService() {
        startedFirewall();
        newProcess();

        service().onStartCommand(null, 0, 1);

        assertBlocking();
    }

    /** Or else Android 17 forgets to restart it when the process dies. */
    @Test
    public void serviceStaysBoundLikeAndroidBindsAVpn() {
        drainStartedServices();
        ServiceController<ServiceFW> service = Robolectric.buildService(ServiceFW.class).create();
        ShadowApplication shadow = Shadow.extract(app);

        Intent vpn = new Intent("android.net.VpnService").setClassName(app.getPackageName(), ServiceFW.class.getName());
        Intent bound = shadow.getNextStartedService();
        assertTrue("bound with " + bound, vpn.filterEquals(bound));
        assertEquals(1, shadow.getBoundServiceConnections().size());

        service.destroy();
        assertTrue(shadow.getBoundServiceConnections().isEmpty());
    }

    @Test
    public void firewallStaysOffWhenTheUserTurnedItOff() {
        send(startedFirewall(), Global.FIREWALL_STOP);
        newProcess();

        service().onStartCommand(null, 0, 1);

        assertTrue(ShadowVpnBuilder.established.isEmpty());
        assertFalse(Global.getFirewallState());
    }

    @Test
    public void firewallStaysOffWhenAnotherVpnTookOver() {
        startedFirewall().onRevoke();
        ShadowLooper.idleMainLooper();
        newProcess();

        service().onStartCommand(null, 0, 1);

        assertTrue(ShadowVpnBuilder.established.isEmpty());
    }

    /** Android calls it on a thread of its own, here when the new tunnel has just come up. */
    @Test
    public void anotherVpnThatTakesOverWhileWeStartIsNoticed() {
        ServiceFW service = startedFirewall();
        send(service, Global.FIREWALL_STOP);
        SharedPreferences.OnSharedPreferenceChangeListener whileStarting = (p, key) -> {
            if (Global.isFirewallWanted()) {
                Thread binder = new Thread(service::onRevoke);
                binder.start();
                try {
                    binder.join();
                } catch (InterruptedException e) {
                    throw new AssertionError(e);
                }
            }
        };
        prefs.registerOnSharedPreferenceChangeListener(whileStarting);

        send(service, Global.FIREWALL_START);
        ShadowLooper.idleMainLooper();

        assertFalse(Global.getFirewallState());
        assertNull(ServiceFW.vpnInterface);
        assertFalse(Global.isFirewallWanted());
    }

    /** Then nobody calls onRevoke(), and Android would let us take it back when the phone starts. */
    @Test
    public void vpnThatTookOverWhileAndroidRestartedUsStays() {
        startedFirewall();
        newProcess();
        ShadowVpnBuilder.revoked = true;

        service().onStartCommand(null, 0, 1);

        assertFalse(Global.getFirewallState());
        assertNull(commandAfterBoot());
    }

    @Test
    public void warningGoesAwayOnceTheFirewallIsOn() {
        ServiceFW service = startedFirewall();
        service.onRevoke();
        ShadowLooper.idleMainLooper();
        assertEquals(app.getString(R.string.notify_firewall_lost), notificationText(Global.NOTIFICATION_PROBLEM));

        send(service, Global.FIREWALL_START);

        assertNull(notification(Global.NOTIFICATION_PROBLEM));
    }

    /** The old tunnel is still up, and is what the user wants again. */
    @Test
    public void warningGoesAwayIfTheUserUndoesTheChange() {
        ServiceFW service = startedFirewall();
        ShadowVpnBuilder.failure = new IllegalStateException("Cannot create interface");
        toggle(10124);
        send(service, Global.FIREWALL_RESTART);
        assertNotNull(notification(Global.NOTIFICATION_PROBLEM));

        toggle(10124);
        send(service, Global.FIREWALL_RESTART);

        assertNull(notification(Global.NOTIFICATION_PROBLEM));
        assertTrue(Global.getFirewallState());
    }

    @Test
    public void upgradeRestartsTheFirewall() {
        startedFirewall();
        newProcess();
        drainStartedServices();

        new BroadcastReceiverBoot().onReceive(app, new Intent(Intent.ACTION_MY_PACKAGE_REPLACED));

        assertEquals(Global.FIREWALL_REPLACE, nextCommand());
    }

    @Test
    public void upgradeDoesNotStartAFirewallThatWasOff() {
        send(startedFirewall(), Global.FIREWALL_STOP);
        newProcess();
        drainStartedServices();

        new BroadcastReceiverBoot().onReceive(app, new Intent(Intent.ACTION_MY_PACKAGE_REPLACED));

        assertNull(nextCommand());
    }

    private String commandAfterBoot() {
        newProcess();
        drainStartedServices();
        new BroadcastReceiverBoot().onReceive(app, new Intent(Intent.ACTION_BOOT_COMPLETED));
        return nextCommand();
    }

    @Test
    public void firewallComesBackWhenThePhoneStarts() {
        startedFirewall();

        assertEquals(Global.FIREWALL_BOOT, commandAfterBoot());
        send(service(), Global.FIREWALL_BOOT);
        assertBlocking();
    }

    /** Android would even let us take the VPN back from the app that the user chose instead. */
    @Test
    public void phoneDoesNotStartAFirewallThatWasOff() {
        assertNull("never used", commandAfterBoot());
        send(startedFirewall(), Global.FIREWALL_STOP);
        assertNull("turned off", commandAfterBoot());
        send(service(), Global.FIREWALL_START);
        service().onRevoke();
        ShadowLooper.idleMainLooper();
        assertNull("another VPN", commandAfterBoot());
    }

    @Test
    public void userCanKeepTheFirewallOffWhenThePhoneStarts() {
        startedFirewall();
        Global.setEnableBoot(false);

        assertNull(commandAfterBoot());

        // It is off and the user knows, so nothing else may turn it on later
        assertFalse(Global.isFirewallWanted());
    }

    @Test
    public void alwaysOnVpnStaysOnWithoutFirewallOnBoot() {
        startedFirewall(); // by Android, before it tells us that the phone has started
        Global.setEnableBoot(false);

        new BroadcastReceiverBoot().onReceive(app, new Intent(Intent.ACTION_BOOT_COMPLETED));

        assertTrue(Global.getFirewallState());
        assertTrue(Global.isFirewallWanted()); // or it would not come back if the process dies
    }

    @Test
    public void userIsToldIfTheFirewallCannotStartWithThePhone() {
        startedFirewall();
        ShadowVpnService.setPrepareResult(new Intent("consent"));

        assertNull(commandAfterBoot());

        assertEquals(app.getString(R.string.notify_firewall_fail3),
                notification(555).extras.getString(Notification.EXTRA_TEXT));
    }

    @Test
    public void newTunnelIsUpBeforeTheOldOneCloses() {
        ServiceFW service = startedFirewall();
        ParcelFileDescriptor old = ServiceFW.vpnInterface;
        ShadowVpnBuilder.previous = old;

        toggle(10124);
        send(service, Global.FIREWALL_RESTART);

        assertEquals(2, ShadowVpnBuilder.established.size());
        assertEquals(true, ShadowVpnBuilder.previousWasUp);
        assertFalse(old.getFileDescriptor().valid());
        assertTrue(ServiceFW.vpnInterface.getFileDescriptor().valid());
    }

    @Test
    public void oldTunnelStaysUpIfTheNewOneFails() {
        ServiceFW service = startedFirewall();
        ParcelFileDescriptor old = ServiceFW.vpnInterface;
        ShadowVpnBuilder.failure = new IllegalStateException("Cannot create interface");

        toggle(10124);
        send(service, Global.FIREWALL_RESTART);

        assertEquals(old, ServiceFW.vpnInterface);
        assertTrue(old.getFileDescriptor().valid());
        assertTrue(Global.getFirewallState());
    }

    private int tunnels() {
        return ShadowVpnBuilder.established.size();
    }

    /** The user sees the result of a tap: nothing waits for the next one. */
    @Test
    public void everyChangeCountsAtOnce() {
        installAllowed("alpha.app", 10123);
        installAllowed("beta.app", 10124);
        ServiceFW service = service();
        send(service, Global.FIREWALL_START);
        drainStartedServices();

        int tunnels = 1;
        for (int uid : new int[]{10123, 10124}) {
            Global.toggleApp(uid);
            send(service, nextCommand());
            assertEquals(++tunnels, tunnels());
            assertTrue(ServiceFW.isBlocking(uid));
        }
        Global.toggleApp(10123);
        send(service, nextCommand());
        assertEquals(++tunnels, tunnels());
        assertFalse(ServiceFW.isBlocking(10123));
        assertTrue(ServiceFW.isBlocking(10124));
    }

    /** Only if the user takes the risk. The rest stays blocked. */
    @Test
    public void userCanLetBlockedAppsUseDns() {
        privateDns("one.one.one.one");
        installBlocked("alpha.app", 10123);
        ServiceFW service = service();
        send(service, Global.FIREWALL_START);
        assertEquals(Collections.singletonList("10.6.6.6"), ShadowVpnBuilder.last().dns);
        drainStartedServices();

        Global.setBlocksDns(false);
        assertEquals(Global.FIREWALL_RESTART, nextCommand());
        send(service, Global.FIREWALL_RESTART);

        assertEquals(2, tunnels());
        assertTrue(ShadowVpnBuilder.last().dns.isEmpty());
        assertEquals(Arrays.asList("0.0.0.0/0", "::/0"), ShadowVpnBuilder.last().routes);
        assertTrue(ShadowVpnBuilder.last().allowed.contains("alpha.app"));

        Global.setBlocksDns(true);
        send(service, Global.FIREWALL_RESTART);
        assertEquals(3, tunnels());
        assertEquals(Collections.singletonList("10.6.6.6"), ShadowVpnBuilder.last().dns);
    }

    /** Allows DNS for one provider. Returns with the firewall on. */
    private ServiceFW firewallThatAllowsDns() {
        privateDns("one.one.one.one");
        Global.setBlocksDns(false);
        ServiceFW service = service();
        send(service, Global.FIREWALL_START);
        assertTrue(ShadowVpnBuilder.last().dns.isEmpty());
        drainStartedServices();
        return service;
    }

    /** The user allowed it for another one. Android tells us at once, also while no screen is open. */
    @Test
    public void newProviderStartsBlocked() {
        ServiceFW service = firewallThatAllowsDns();

        privateDns("dns.google");
        assertTrue(Global.blocksDns());
        send(service, nextCommand());

        assertEquals(2, tunnels());
        assertEquals(Collections.singletonList("10.6.6.6"), ShadowVpnBuilder.last().dns);
    }

    /** Android has no reason to warn then, so there is none to allow DNS. */
    @Test
    public void dnsIsBlockedWithoutAProvider() {
        ServiceFW service = firewallThatAllowsDns();

        privateDns(null);
        assertTrue(Global.blocksDns());
        send(service, nextCommand());

        assertEquals(2, tunnels());
        assertEquals(Collections.singletonList("10.6.6.6"), ShadowVpnBuilder.last().dns);
    }

    /** Whoever sets one finds it blocked, also if it is one that they had before. */
    @Test
    public void providerThatComesBackStartsBlocked() {
        for (String other : new String[]{null, "dns.google"}) {
            privateDns("one.one.one.one");
            Global.setBlocksDns(false);
            ShadowLooper.idleMainLooper();
            assertFalse(Global.blocksDns());

            privateDns(other);
            ShadowLooper.idleMainLooper(); // Android tells us
            privateDns("one.one.one.one");

            assertTrue(Global.blocksDns());
        }
    }

    /** Nobody told us, as we were not running. */
    @Test
    public void providerThatIsGoneWhenWeStartIsForgotten() {
        privateDns("one.one.one.one");
        prefs.edit().putString("settingsDnsAllowedFor", "dns.google").commit();

        startApp();
        privateDns("dns.google");

        assertTrue(Global.blocksDns());
    }

    /** It was blocked before, so nothing gets out in between. */
    @Test
    public void firstProviderDoesNotReplaceTheTunnel() {
        ServiceFW service = service();
        send(service, Global.FIREWALL_START);
        drainStartedServices();
        assertEquals(Collections.singletonList("10.6.6.6"), ShadowVpnBuilder.last().dns);

        privateDns("one.one.one.one");
        assertTrue(Global.blocksDns());
        for (String command = nextCommand(); command != null; command = nextCommand()) {
            send(service, command);
        }

        assertEquals(1, tunnels());
    }

    @Test
    public void newProviderDoesNotTurnTheFirewallOn() {
        privateDns("one.one.one.one");

        assertNull(nextCommand());
    }

    @Test
    public void tunnelIsNotReplacedByTheSameTunnel() {
        ServiceFW service = startedFirewall();

        send(service, Global.FIREWALL_RESTART);
        assertEquals(1, ShadowVpnBuilder.established.size());

        prefs.edit().putString("settingsSubnet", "192.168.1.0/24").commit();
        send(service, Global.FIREWALL_RESTART);
        assertEquals(2, ShadowVpnBuilder.established.size());
        // With the same list Android swaps the tunnels without letting anything out
        assertEquals(ShadowVpnBuilder.established.get(0).allowed, ShadowVpnBuilder.last().allowed);
    }

    /** The two commands can overtake the state of the firewall. */
    @Test
    public void changeOfARuleDoesNotUndoTurningItOff() {
        ServiceFW service = startedFirewall();

        toggle(10124);
        send(service, Global.FIREWALL_STOP);
        send(service, Global.FIREWALL_RESTART);

        assertFalse(Global.getFirewallState());
    }

    @Test
    public void newAppsAreBlockedInARunningFirewall() {
        startedFirewall();

        install("new.app", 10125, "New");
        Global.getAppList();

        assertEquals(Global.FIREWALL_RESTART, nextCommand());
        send(service(), Global.FIREWALL_RESTART);
        assertTrue(ShadowVpnBuilder.last().allowed.contains("new.app"));
    }

    @Test
    public void newAppIsBlockedAsSoonAsItIsInstalled() {
        startedFirewall();
        Global.appListState = Global.APPLIST_DOING; // the slow scan does not matter

        install("new.app", 10125, "New");
        packageAdded("new.app");

        assertEquals(Global.FIREWALL_RESTART, nextCommand());
        send(service(), Global.FIREWALL_RESTART);
        assertTrue(ShadowVpnBuilder.last().allowed.contains("new.app"));
        Global.appListState = Global.APPLIST_DONE;
    }

    @Test
    public void blockedAppIsBlockedAsSoonAsItIsReinstalled() {
        startedFirewall();
        Global.appListState = Global.APPLIST_DOING;

        uninstall(EVIL);
        install(EVIL, 10126, EVIL);
        packageAdded(EVIL);

        assertEquals(Global.FIREWALL_RESTART, nextCommand());
        send(service(), Global.FIREWALL_RESTART);
        assertTrue(ShadowVpnBuilder.last().uids.contains(10126));
        Global.appListState = Global.APPLIST_DONE;
    }

    @Test
    public void appsFromBeforeTheFirewallAreNotBlocked() {
        prefs.edit().clear().commit(); // never used before
        install(GOOD, 10124, "Good");

        Global.getAppList();

        assertEquals(Rules.ALLOWED, Rules.get(10124));
    }

    // Folded or not, the user has to see which app it is, and what happened to it
    private void assertNewAppNotification(int title) {
        Bundle extras = notification(200).extras;
        assertEquals(app.getString(title), extras.getString(Notification.EXTRA_TITLE));
        assertEquals(app.getString(title), extras.getString(Notification.EXTRA_TITLE_BIG, app.getString(title)));
        assertEquals("New", extras.getString(Notification.EXTRA_TEXT));
        assertEquals("New", extras.getString(Notification.EXTRA_BIG_TEXT));
    }

    @Test
    public void userIsToldThatANewAppIsBlocked() {
        startedFirewall();

        install("new.app", 10125, "New");
        packageAdded("new.app");
        waitForAppList();

        assertNewAppNotification(R.string.new_apps_blocked);
    }

    /** Its rule blocks it, but only once the firewall is on. */
    @Test
    public void userIsNotToldThatANewAppIsBlockedWhileTheFirewallIsOff() {
        install("new.app", 10125, "New");
        Global.getAppList();

        assertTrue(Rules.isBlocked(Rules.get(10125)));
        assertNewAppNotification(R.string.new_apps_found);
    }

    @Test
    public void newAppIsOnlyNotifiedIfTheUserTurnedBlockingOff() {
        startedFirewall();
        prefs.edit().putInt("settingsAutoFW", 0).commit();

        install("new.app", 10125, "New");
        packageAdded("new.app");
        waitForAppList();

        assertNull(nextCommand());
        assertEquals(20, Rules.get(10125));
        assertNewAppNotification(R.string.new_apps_found);
    }

    @Test
    public void appInstalledDuringAScanIsNotMissed() {
        // The scan writes a rule for new.app when it already has the list of installed apps
        SharedPreferences.OnSharedPreferenceChangeListener duringScan =
                new SharedPreferences.OnSharedPreferenceChangeListener() {
            private boolean installed = false;

            @Override
            public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
                if (!installed) {
                    installed = true;
                    install("late.app", 10126, "Late");
                    packageAdded("late.app");
                    waitForAppList();
                    assertNull(Global.appListFW.get(10126));
                }
            }
        };
        prefs.registerOnSharedPreferenceChangeListener(duringScan);

        install("new.app", 10125, "New");
        Global.getAppList();
        waitForAppList();

        assertNotNull(Global.appListFW.get(10125));
        assertNotNull(Global.appListFW.get(10126));
    }

    @Test
    public void appWithoutInternetIsIgnored() {
        startedFirewall();

        install("offline.app", 10125, "Offline");
        packages().getInternalMutablePackageInfo("offline.app").requestedPermissions = null;
        packageAdded("offline.app");

        assertNull(nextCommand());
        assertEquals(Rules.NONE, Rules.get(10125));
    }

    @Test
    public void firewallStartsWhileTheAppListIsBuilding() {
        startedFirewall();
        newProcess();
        Global.appListState = Global.APPLIST_DOING;

        send(service(), Global.FIREWALL_BOOT);

        assertBlocking();
        Global.appListState = Global.APPLIST_DONE;
    }

    /** Then the old tunnel is dead too: Android returns null if we are not the VPN any more. */
    @Test
    public void firewallIsOffIfAndroidTookTheVpnAway() {
        ServiceFW service = startedFirewall();
        ShadowVpnBuilder.revoked = true;

        toggle(10124);
        send(service, Global.FIREWALL_RESTART);

        assertNull(ServiceFW.vpnInterface);
        assertFalse(Global.getFirewallState());
    }

    @Test
    public void firewallIsOffIfItCannotStart() {
        install(GOOD, 10124, "Good");
        Global.getAppList();
        ShadowVpnBuilder.failure = new IllegalStateException("Cannot create interface");

        send(service(), Global.FIREWALL_START);

        assertFalse(Global.getFirewallState());
    }

    @Test
    public void nothingIsLeftOfADestroyedFirewall() throws Exception {
        installBlocked(EVIL, 10123);
        ServiceController<ServiceFW> service = Robolectric.buildService(ServiceFW.class).create();
        send(service.get(), Global.FIREWALL_START);
        ParcelFileDescriptor tunnel = ServiceFW.vpnInterface;
        assertTrue(tunnel.getFileDescriptor().valid());

        service.destroy();

        assertFalse(tunnel.getFileDescriptor().valid());
        assertNull(ServiceFW.vpnInterface);
        assertFalse(Global.getFirewallState());
        assertFalse(scansNowAndThen());
    }

    /** An app that we missed for any reason must not stay out of the firewall. */
    @Test
    public void runningFirewallScansNowAndThen() {
        ServiceFW service = startedFirewall();
        assertTrue(scansNowAndThen());

        send(service, Global.FIREWALL_STOP);
        assertFalse(scansNowAndThen());
    }

    private boolean scansNowAndThen() {
        waitForAppList();
        ShadowLooper.idleMainLooper();
        int before = Global.appListFW.size();
        install("missed.app" + before, 10500 + before, "Missed");
        ShadowLooper.idleMainLooper(2, TimeUnit.HOURS);
        waitForAppList();
        return Global.appListFW.size() > before;
    }

    /** Android would show that it is on for as long as the service runs, and it would use memory for nothing. */
    @Test
    public void serviceStopsWithTheFirewall() {
        ServiceFW service = startedFirewall();
        send(service, Global.FIREWALL_WIDGET);
        assertFalse(((ShadowService) Shadow.extract(service)).isStoppedBySelf());

        send(service, Global.FIREWALL_STOP);

        assertTrue(((ShadowService) Shadow.extract(service)).isStoppedBySelf());
        assertTrue(((ShadowService) Shadow.extract(service)).isForegroundStopped());
        assertEquals(app.getString(R.string.notify_firewall_off),
                notification(Global.NOTIFICATION_OFF).extras.getString(Notification.EXTRA_TEXT));
    }

    @Test
    public void everythingGoesIntoTheTunnel() {
        startedFirewall();

        assertEquals(Arrays.asList("0.0.0.0/0", "::/0"), ShadowVpnBuilder.last().routes);
        assertTrue(ShadowVpnBuilder.last().excluded.isEmpty());
    }

    @Test
    public void onlyTheSubnetOfTheUserStaysOut() {
        for (String subnet : new String[]{"192.168.1.0/24", "255.255.255.0/24", "10.6.6.6/32"}) {
            prefs.edit().putString("settingsSubnet", subnet).commit();
            startedFirewall();

            assertEquals(Arrays.asList("0.0.0.0/0", "::/0"), ShadowVpnBuilder.last().routes);
            assertEquals(Collections.singletonList(subnet), ShadowVpnBuilder.last().excluded);
        }
    }

    /** Better no local network than no firewall. */
    @Test
    public void firewallStartsWithoutAnInvalidSubnet() {
        for (String subnet : new String[]{"192.168.1.0", "192.168.1.0/33", "/"}) {
            prefs.edit().putString("settingsSubnet", subnet).commit();
            startedFirewall();

            assertBlocking();
            assertTrue(ShadowVpnBuilder.last().excluded.isEmpty());
        }
    }
}
