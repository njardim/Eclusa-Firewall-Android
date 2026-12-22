package net.stargw.karma;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Intent;
import android.os.ParcelFileDescriptor;

import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowApplication;

/** The firewall must stay on, and must not leak, whatever Android or other apps do to it. */
public class FirewallTest extends FirewallTestCase {

    private static final String EVIL = "evil.app";
    private static final String GOOD = "good.app";

    private ServiceFW startedFirewall() {
        install(GOOD, 10124, "Good");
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
        newProcess();

        service().onStartCommand(null, 0, 1);

        assertTrue(ShadowVpnBuilder.established.isEmpty());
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

    @Test
    public void tunnelIsNotReplacedByTheSameTunnel() {
        ServiceFW service = startedFirewall();

        send(service, Global.FIREWALL_RESTART);
        assertEquals(1, ShadowVpnBuilder.established.size());

        prefs.edit().putString("settingsSubnet", "192.168.1.0/24").commit();
        send(service, Global.FIREWALL_RESTART);
        assertEquals(2, ShadowVpnBuilder.established.size());
    }

    @Test
    public void newAppsAreBlockedInARunningFirewall() {
        startedFirewall();
        prefs.edit().putInt("settingsAutoFW", 1).commit();

        install("new.app", 10125, "New");
        Global.getAppList();

        assertEquals(Global.FIREWALL_RESTART, nextCommand());
        send(service(), Global.FIREWALL_RESTART);
        assertTrue(ShadowVpnBuilder.last().allowed.contains("new.app"));
    }
}
