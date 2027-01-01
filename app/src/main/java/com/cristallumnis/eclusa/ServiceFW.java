// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.net.InetAddresses;
import android.net.IpPrefix;
import android.net.VpnService;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;

import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** The firewall: a VPN that leads nowhere, and that only the blocked apps are in. */
public class ServiceFW extends VpnService {

    private static final String VPN_ADDRESS = "10.6.6.6";
    private static final int PHONE_START_WAIT = 1000; // milliseconds, once each time the phone starts
    private static final int SCAN_INTERVAL = 3600000; // milliseconds

    static ParcelFileDescriptor vpnInterface = null;

    // What the running VPN was created with
    private static Set<Integer> blockedUids = Collections.emptySet();
    private static String excludedSubnet = "";

    // If the new VPN names the same apps as the old one, Android keeps the UIDs of the old one.
    // But an app that is installed again has another UID, and would not be blocked. So the list
    // has to differ when the UIDs do: naming ourselves twice does that, and blocks nothing more.
    private static boolean namedTwice = false;

    // The tunnel is up, but no service was started that looks after it: see phoneStarted()
    private static boolean unattended = false;

    // Android tells us about new apps, and this finds any that we missed. It restarts the VPN only
    // if a blocked app is not in it. While the phone sleeps, so does this.
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable scan = new Runnable() {
        @Override
        public void run() {
            Global.getAppListBackground();
            handler.postDelayed(this, SCAN_INTERVAL);
        }
    };

    //
    // Android binds to us while the VPN is up. When our process dies, Android 17 can remove that
    // binding before it handles the death. If it was the last one with that intent, Android
    // cannot tell a dead service to unbind, and forgets to restart it (START_STICKY). So we have
    // a binding of our own, with the same intent.
    //
    private final ServiceConnection ownBinding = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        Logs.myLog("ServiceFW - onCreate()", 2);

        // No BIND_AUTO_CREATE: it must not keep us running once we are stopped
        bindService(new Intent(SERVICE_INTERFACE).setClass(this, ServiceFW.class), ownBinding, 0);
    }

    static boolean isBlocking(int uid) {
        return blockedUids.contains(uid);
    }

    // Only the user can choose that, in the settings of Android
    static boolean isAlwaysOnVpn() {
        return new ServiceFW().isAlwaysOn();
    }

    //
    // The blocked apps that are installed. They are firewalled by package name, but in reality it is by
    // UID. Straight from the stored rules: the app list may not be ready yet, and building it takes too
    // long to wait for here.
    //
    private static Map<String, Integer> blockedApps() {
        PackageManager packageManager = Global.getContext().getPackageManager();
        Map<String, Integer> apps = new LinkedHashMap<>();
        for (String packageName : Rules.blocked()) {
            try {
                apps.put(packageName, packageManager.getPackageUid(packageName, 0));
            } catch (PackageManager.NameNotFoundException e) {
                Logs.myLog("Blocked App not installed: " + packageName, 2);
            }
        }
        return apps;
    }

    // Our own is always one of them: see buildVPN()
    private static Set<Integer> uidsOf(Map<String, Integer> apps) {
        Set<Integer> uids = new HashSet<>(apps.values());
        uids.add(Global.getContext().getApplicationInfo().uid);
        return uids;
    }

    private static Builder buildVPN(Map<String, Integer> apps) {
        Context context = Global.getContext();

        // It only wants to know the class of the service, so there does not have to be one yet
        Builder builder = new ServiceFW().new Builder();
        builder.setSession(context.getString(R.string.app_name));
        builder.addAddress(VPN_ADDRESS, 32);
        builder.addAddress("fd00:1:fd00:1:fd00:1:fd00:1", 128);

        // Without a DNS server Android sends the queries of blocked apps to the normal network.
        // Nothing listens on our own address, and an excluded subnet cannot route it elsewhere.
        // If the user has set a private DNS provider, Android tests it in here each time a rule changes,
        // and warns that it cannot be accessed. That is so: letting it through would let their queries out.
        builder.addDnsServer(VPN_ADDRESS);

        builder.addRoute("0.0.0.0", 0);
        builder.addRoute("::", 0);
        excludeSubnet(builder, Global.getSubnet());

        // Add our app to make sure at least one app is blocked. With none, Android blocks them all
        addOurselves(builder);

        Logs.myLog("Number of blocked apps = " + apps.size(), 1);
        apps.forEach((packageName, uid) -> {
            try {
                builder.addAllowedApplication(packageName);
                Logs.myLog("Block App: " + getAppName(packageName, uid) + " [" + packageName + "] u" + uid, 1);
            } catch (PackageManager.NameNotFoundException e) {
                Logs.myLog("Blocked App is gone already: " + packageName, 2);
            }
        });
        return builder;
    }

    private static void addOurselves(Builder builder) {
        try {
            builder.addAllowedApplication(Global.getContext().getPackageName());
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e); // we are installed
        }
    }

    // The name from the app list, if we have it already
    private static String getAppName(String packageName, int uid) {
        AppInfo app = Global.appListFW.get(uid);
        AppInfo.Package info = (app == null) ? null : app.packages.get(packageName);
        return (info == null) ? packageName : info.name;
    }

    // If it is not valid the blocked apps cannot use it: better than no firewall
    private static void excludeSubnet(Builder builder, String subnet) {
        if (subnet.isEmpty()) {
            return;
        }
        try {
            String[] parts = subnet.split("/");
            builder.excludeRoute(new IpPrefix(InetAddresses.parseNumericAddress(parts[0]), Integer.parseInt(parts[1])));
            Logs.myLog("Allow Local: " + subnet, 1);
        } catch (RuntimeException e) {
            Logs.myLog("Cannot allow local: " + subnet + ": " + e, 1);
        }
    }

    //
    // The first thing that we do after the phone starts, and before Global.onCreate() returns.
    //
    // Android tells the apps that asked for it that the phone has started, and we are first in line:
    // see the manifest. It starts one app after another. Before the next one, Android 14 waits until
    // our receiver returns, and newer versions wait until Global.onCreate() does. So with the tunnel up
    // by then, those apps have no time without the firewall. A service would start too late for that.
    //
    static void phoneStarted() {
        if (!Global.isFirewallWanted() || !Global.settingsEnableBoot || Global.isAskFirst()
                || (prepare(Global.getContext()) != null)) {
            return; // boot() does the rest
        }
        try {
            if (openTunnel(blockedApps())) {
                unattended = true;
                Global.setFirewallState(true);
                // Android applies the rules of the tunnel a moment after it gives it to us, and does
                // not say when. The next app needs longer than that to start, but do not count on it.
                SystemClock.sleep(PHONE_START_WAIT);
            }
        } catch (RuntimeException e) {
            Logs.myLog("ServiceFW - no early start: " + e, 1); // boot() tries again, and tells the user
        }
    }

    // Start the service that looks after the tunnel, if we do not have one yet
    static boolean attend(Context context) {
        return unattended && start(context, Global.FIREWALL_BOOT);
    }

    //
    // The phone has started, or Android says so because the user opened us after a "Force stop".
    // Turn the firewall on, but only if it was on. If the user chose another VPN since, Android
    // would let us take it back without asking.
    //
    static void boot(Context context) {
        // Android also stops and starts a profile while the phone stays on, such as when the user pauses
        // the work apps. Global.onCreate() cannot see that, so the tunnel has to open here: as soon as we
        // know it, as the service needs longer
        if (!Global.getFirewallState()) {
            phoneStarted();
        }
        if (attend(context)) {
            return;
        }
        // It is on already if we heard this before the user unlocked the phone, or as the Always-on VPN
        if (!Global.isFirewallWanted() || Global.getFirewallState()) {
            return;
        }
        if (Global.isAskFirst()) {
            Global.setFirewallWanted(false);
            notifyProblem(context.getString(R.string.notify_firewall_lost));
        } else if (Global.settingsEnableBoot) {
            start(context, Global.FIREWALL_BOOT);
        } else {
            Global.setFirewallWanted(false);
        }
    }

    // We were upgraded. That killed the process, so the firewall state is always off by now
    static void replace(Context context) {
        if (Global.isFirewallWanted()) {
            start(context, Global.FIREWALL_REPLACE);
        }
    }

    //
    // Start from outside the GUI, which has to be as a foreground service. Newer versions of
    // Android throw an exception if the user has not let us be the VPN, so check that first.
    //
    static boolean start(Context context, String command) {
        if (prepare(context) != null) {
            Logs.myLog("ServiceFW - no consent to be the VPN", 1);
            notifyProblem(noVPN(command));
            return false;
        }
        context.startForegroundService(new Intent(context, ServiceFW.class).putExtra("command", command));
        return true;
    }

    // Android does not let us be the VPN
    private static String noVPN(String command) {
        int message = R.string.notify_firewall_fail1;
        if (command.equals(Global.FIREWALL_BOOT)) {
            message = R.string.notify_firewall_fail3;
        } else if (command.equals(Global.FIREWALL_RECOVER)) {
            message = R.string.notify_firewall_fail4;
        }
        return Global.getContext().getString(message);
    }

    // Returns false if Android does not let us be the VPN. It can also throw an exception
    private static boolean openTunnel(Map<String, Integer> apps) {
        Builder builder = buildVPN(apps);
        Set<Integer> uids = uidsOf(apps);
        boolean nameTwice = uids.equals(blockedUids) ? namedTwice : !namedTwice;
        if (nameTwice) {
            addOurselves(builder);
        }

        // An old VPN stays up until the new one has replaced it. Closing it first would let
        // every blocked app out in between. If the new one fails we still have the old one.
        // There is still a short gap: Android 17 removes the rules of the old VPN just before it
        // adds those of the new one. Nothing we can do about that, except not replacing it.
        ParcelFileDescriptor newInterface = builder.establish();
        if (newInterface == null) {
            return false;
        }
        closeTunnel(); // the old one
        vpnInterface = newInterface;
        blockedUids = uids;
        namedTwice = nameTwice;
        excludedSubnet = Global.getSubnet();
        return true;
    }

    private static void closeTunnel() {
        unattended = false;
        if (vpnInterface != null) {
            try {
                vpnInterface.close();
            } catch (IOException e) {
                Logs.myLog("ServiceFW - Problem closing VPN interface: " + e, 2);
            }
            vpnInterface = null;
        }
    }

    private void startVPN(String command) {
        Map<String, Integer> apps = blockedApps();

        // Replacing the VPN lets blocked apps out for a moment: see openTunnel()
        boolean upToDate = Global.getFirewallState() && uidsOf(apps).equals(blockedUids)
                && Global.getSubnet().equals(excludedSubnet);
        if (upToDate && !unattended) {
            Logs.myLog("ServiceFW - VPN already up to date", 2);
            Global.notificationManager.cancel(Global.NOTIFICATION_PROBLEM);
            return;
        }

        try {
            if (!upToDate && !openTunnel(apps)) {
                // Another app is the VPN now, so if we had a tunnel it is dead: do not say that we are
                // on. Android did not tell us if that happened while it restarted us: do not take it back
                Global.setFirewallWanted(false);
                closeVPN();
                notifyProblem(noVPN(command));
                return;
            }
        } catch (RuntimeException e) {
            Logs.myLog("ServiceFW - Cannot start: " + e, 1);
            notifyProblem(getString(R.string.notify_firewall_fail2, e.toString()));
            return;
        }

        Logs.myLog("Firewall Enabled: " + command, 1);
        unattended = false;
        handler.removeCallbacks(scan);
        handler.postDelayed(scan, SCAN_INTERVAL);
        Global.notificationManager.cancel(Global.NOTIFICATION_OFF);
        Global.notificationManager.cancel(Global.NOTIFICATION_PROBLEM);
        Global.setAskFirst(false);
        Global.setFirewallWanted(true);
        Global.setFirewallState(true);
    }

    private void closeVPN() {
        handler.removeCallbacks(scan);
        closeTunnel();
        if (Global.getFirewallState()) {
            Global.setFirewallState(false);
        }
    }

    // Not by the user
    private void lostVPN(String reason) {
        boolean wasOn = Global.getFirewallState();
        closeVPN();
        if (wasOn) {
            Logs.myLog(reason, 1);
            notifyProblem(getString(R.string.notify_firewall_lost));
        }
    }

    // Android calls this on another thread, maybe while we start: wait until we have, or we would say
    // that the firewall is on
    @Override
    public void onRevoke() {
        handler.post(() -> {
            // The user chose another VPN: do not take it back
            Global.setFirewallWanted(false);
            lostVPN("Firewall revoked by Android!");
            super.onRevoke();
        });
    }

    @Override
    public void onDestroy() {
        unbindService(ownBinding);
        lostVPN("Firewall destroyed by Android!");
        super.onDestroy();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String command = Global.FIREWALL_RECOVER; // Android restarts us like this after our process was killed
        if (intent != null) {
            command = intent.getStringExtra("command");
            if (command == null) {
                command = Global.FIREWALL_ALWAYS_ON; // Android starts the Always-on VPN like this
            }
        }
        Logs.myLog("ServiceFW - onStartCommand(): " + command, 2);

        switch (command) {
            case Global.FIREWALL_STOP:
                Global.setFirewallWanted(false);
                closeVPN();
                Logs.myLog("Firewall Disabled!", 1);
                Global.notificationManager.notify(Global.NOTIFICATION_OFF, Global.notification(
                        Global.CHANNEL_START_STOP, getString(R.string.notify_firewall_off)).build());
                break;
            case Global.FIREWALL_RECOVER:
            case Global.FIREWALL_RESTART: // the user may have turned it off since
                if (Global.isFirewallWanted()) {
                    startVPN(command);
                }
                break;
            case Global.FIREWALL_BOOT:
            case Global.FIREWALL_WIDGET:
            case Global.FIREWALL_QS:
            case Global.FIREWALL_REPLACE:
                // Android wants this from everybody who uses start()
                startForeground(Global.NOTIFICATION_ON, Global.notificationOn());
                startVPN(command);
                break;
            default:
                startVPN(command);
        }

        if (!Global.getFirewallState()) {
            // Nothing to look after, and nobody should read that the firewall is on
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf(startId);
        }
        return START_STICKY;
    }

    private static void notifyProblem(String message) {
        Logs.myLog("Problem: " + message, 1);
        Global.notificationManager.notify(Global.NOTIFICATION_PROBLEM,
                Global.notification(Global.CHANNEL_ABORT, message)
                        .setSmallIcon(Global.getFirewallState() ? R.drawable.ic_shield : R.drawable.ic_alert).build());
    }
}
