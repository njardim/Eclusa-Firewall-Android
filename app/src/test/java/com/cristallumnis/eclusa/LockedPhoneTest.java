package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.UserManager;
import android.preference.PreferenceManager;

import org.junit.Test;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowUserManager;

import java.io.File;
import java.io.FileOutputStream;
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

    /** As version 1.1 left it. */
    private SharedPreferences moveToOldStorage() {
        SharedPreferences old = PreferenceManager.getDefaultSharedPreferences(app);
        SharedPreferences.Editor edit = old.edit();
        for (String key : new String[]{"RULE-" + EVIL, "RULE-" + GOOD}) {
            edit.putInt(key, Global.prefs().getInt(key, 0));
        }
        edit.putBoolean("settingsFirewallWanted", true).putBoolean("settingsFirstRun", false).commit();
        Global.prefs().edit().clear().commit();
        return old;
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

    @Test
    public void rulesOfAnOlderVersionStillCount() {
        useFirewall();
        SharedPreferences old = moveToOldStorage();

        startApp();

        assertEquals(Global.FIREWALL_REPLACE, commandAfter(Intent.ACTION_MY_PACKAGE_REPLACED));
        assertTrue(Rules.get(10123) >= Rules.BLOCKED);
        assertEquals(Rules.ALLOWED, Rules.get(10124));
        assertTrue(PreferenceManager.getDefaultSharedPreferences(app).getAll().isEmpty());
        startApp(); // moving them only once must be enough
        assertTrue(Rules.get(10123) >= Rules.BLOCKED);
    }

    /** An update that never ran before the phone started again: the rules are out of reach. */
    @Test
    public void rulesOfAnOlderVersionSurviveALockedStart() {
        useFirewall();
        moveToOldStorage();
        setUnlocked(false);
        startApp();

        assertNull(commandAfter(Intent.ACTION_LOCKED_BOOT_COMPLETED));
        setUnlocked(true);

        // Whatever comes first
        assertEquals(Global.FIREWALL_BOOT, commandAfter(Intent.ACTION_BOOT_COMPLETED));
        unlock();
        assertTrue(Rules.get(10123) >= Rules.BLOCKED);
        assertEquals(Rules.ALLOWED, Rules.get(10124));
    }

    /** Nobody had asked for a log. */
    @Test
    public void logOfAnOlderVersionIsDeleted() throws Exception {
        prefs.edit().putInt("settingsLoggingLevel", 1).commit(); // so did version 1.3 by itself
        File[] logs = {new File(app.getFilesDir(), Logs.FILE_LOG), new File(Global.storage().getFilesDir(), Logs.FILE_LOG)};
        for (File log : logs) {
            try (FileOutputStream out = new FileOutputStream(log)) {
                out.write("an old line\n".getBytes("UTF-8"));
            }
        }

        startApp();

        for (File log : logs) {
            assertFalse(log.getPath(), log.exists());
        }
        assertEquals(0, Global.settingsLogLevel);
    }
}
