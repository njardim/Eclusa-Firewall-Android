package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.UserManager;

import org.junit.Test;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowUserManager;

import java.util.List;

/**
 * After the phone starts, and until the user unlocks it, Android keeps the normal storage of every
 * app locked. Reading it throws an exception, here too. The firewall has to start all the same.
 */
public class LockedPhoneTest extends FirewallTestCase {

    private static final String EVIL = "evil.app";
    private static final String GOOD = "good.app";

    private void setUnlocked(boolean unlocked) {
        ((ShadowUserManager) Shadow.extract(app.getSystemService(Context.USER_SERVICE))).setUserUnlocked(unlocked);
        assertEquals(unlocked, app.getSystemService(UserManager.class).isUserUnlocked());
    }

    private void unlock() {
        setUnlocked(true);
        app.sendBroadcast(new Intent(Intent.ACTION_USER_UNLOCKED));
        ShadowLooper.idleMainLooper();
        waitForAppList();
    }

    private String commandAfter(String action) {
        drainStartedServices();
        new BroadcastReceiverBoot().onReceive(app, new Intent(action));
        return nextCommand();
    }

    private void useFirewall() {
        installAllowed(GOOD, 10124);
        installBlocked(EVIL, 10123);
        send(service(), Global.FIREWALL_START);
    }

    @Test
    public void firewallStartsBeforeTheUserUnlocksThePhone() {
        useFirewall();
        setUnlocked(false);
        startApp();

        assertEquals(Global.FIREWALL_BOOT, commandAfter(Intent.ACTION_LOCKED_BOOT_COMPLETED));
        send(service(), Global.FIREWALL_BOOT);

        assertTrue(ShadowVpnBuilder.last().allowed.contains(EVIL));
        assertFalse(ShadowVpnBuilder.last().allowed.contains(GOOD));
        assertTrue(Global.getFirewallState());
    }

    /** Android does not even tell a component without this that the phone has started. */
    @Test
    public void androidCanStartUsOnALockedPhone() throws Exception {
        List<ResolveInfo> receivers = app.getPackageManager().queryBroadcastReceivers(
                new Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED).setPackage(app.getPackageName()), 0);
        assertEquals(1, receivers.size());
        assertTrue(receivers.get(0).activityInfo.directBootAware);

        List<ResolveInfo> services = app.getPackageManager().queryIntentServices(
                new Intent("android.net.VpnService").setPackage(app.getPackageName()), PackageManager.GET_META_DATA);
        assertEquals(1, services.size());
        assertTrue(services.get(0).serviceInfo.directBootAware);
    }

    @Test
    public void phoneIsUnlockedWithTheFirewallOn() {
        useFirewall();
        setUnlocked(false);
        startApp();
        commandAfter(Intent.ACTION_LOCKED_BOOT_COMPLETED);
        send(service(), Global.FIREWALL_BOOT);
        assertTrue(Global.appListFW.isEmpty()); // Android hides too much to make a list now

        unlock();

        assertEquals(2, Global.appListFW.size());
        assertNull(commandAfter(Intent.ACTION_BOOT_COMPLETED)); // it is on already
        assertEquals(1, ShadowVpnBuilder.established.size());
    }
}
