// Changed from the original version: see README.md
package com.cristallumnis.eclusa;


import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.VpnService;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;


public class ServiceFW extends VpnService implements Runnable {

    private Thread mThread;

    static ParcelFileDescriptor vpnInterface = null;

    private static final String VPN_ADDRESS = "10.6.6.6";

    private static final int PHONE_START_WAIT = 1000; // milliseconds, once each time the phone starts

    // What the running VPN was created with
    private static Set<Integer> blockedUids = Collections.emptySet();
    private static String excludedSubnet = "";

    // If the new VPN names the same apps as the old one, Android keeps the UIDs of the old one.
    // But an app that is installed again has another UID, and would not be blocked. So the list
    // has to differ when the UIDs do: naming ourselves twice does that, and blocks nothing more.
    private static boolean namedTwice = false;

    // The tunnel is up, but no service was started that looks after it: see phoneStarted()
    private static boolean unattended = false;

    // ArrayList<AppInfo> appInfo;

    NotificationManager notificationManager;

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

        Global.getSettings();
        Logs.getLoggingLevel(); // gets level + housekeeping

        Logs.myLog("ServiceFW - OnCreate()", 2);

        notificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);

        // No BIND_AUTO_CREATE: it must not keep us running once we are stopped
        bindService(new Intent(SERVICE_INTERFACE).setClass(this, ServiceFW.class), ownBinding, 0);
    }


    //
    // Notification required to start a foreground service
    //
    private void sendNotificationServiceStart() {

        Logs.myLog("ServiceFW - sendNotificationServiceStart()", 2);

        startForeground(100, Global.notification(Global.CHANNEL_START_STOP, getString(R.string.notify_firewall_on)).build());
    }

    //
    // We cannot cancel a service notification so replace it
    //
    private void sendNotificationServiceStop() {

        Logs.myLog("ServiceFW - sendNotificationServiceStop()", 2);

        notificationManager.notify(100, Global.notification(Global.CHANNEL_START_STOP, getString(R.string.notify_firewall_off)).build());
    }


    private void sendAppBroadcast(String message) {

        Logs.myLog("ServiceFW - sendAppBroadcast(): " + message, 2);

        Global.sendInternal(new Intent(message));

        Global.updateMyWidgets();

    }

    static boolean isBlocking(int uid)
    {
        return blockedUids.contains(uid);
    }

    // Also puts the UIDs that this VPN will block in uids
    private static Builder buildVPN(Set<Integer> uids)
    {
        Logs.myLog("ServiceFW - buildVPN()", 2);

        Context context = Global.getContext();

        // It only wants to know the class of the service, so there does not have to be one yet
        Builder builder = new ServiceFW().new Builder();

        builder.setSession(context.getString(R.string.app_name));

        // VPN address
        builder.addAddress(VPN_ADDRESS, 32); // could be a prob??
        builder.addAddress("fd00:1:fd00:1:fd00:1:fd00:1", 128);

        // Without a DNS server Android sends the queries of blocked apps to the normal network.
        // Nothing listens on our own address, and an excluded subnet cannot route it elsewhere.
        builder.addDnsServer(VPN_ADDRESS);

        SharedPreferences p = Global.prefs();
        Global.settingsSubnet = p.getString("settingsSubnet", "");

        // Add an IPv4 subnet
        if (!Global.settingsSubnet.isEmpty())
        {
            addSubnet(builder);
        } else {
            builder.addRoute("0.0.0.0", 0);
        }

        // IPv6
        builder.addRoute("0:0:0:0:0:0:0:0", 0);

        // Add our app to make sure at least one app is blocked. With none, Android blocks them all
        addOurselves(builder);
        uids.add(context.getApplicationInfo().uid);

        // Straight from the stored rules: the app list may not be ready yet, and building it
        // takes too long to wait for here.
        List<String> blocked = Rules.blocked();

        Logs.myLog("Start VPN with number of blocked apps = " + blocked.size(), 1);

        for (String packageName : blocked) {
            // App is firewalled by package name, but in reality it is by UID
            try {
                int uid = context.getPackageManager().getApplicationInfo(packageName, 0).uid;
                builder.addAllowedApplication(packageName);
                uids.add(uid);
                Logs.myLog("Block App: " + getAppName(packageName, uid) + " [" + packageName + "] u" + uid, 1);
            } catch (PackageManager.NameNotFoundException e) {
                Logs.myLog("Blocked App not installed: " + packageName, 2);
            }
        }
        return builder;
    }

    private static void addOurselves(Builder builder)
    {
        try {
            builder.addAllowedApplication(Global.getContext().getPackageName());
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e); // we are installed
        }
    }

    // The name from the app list, if we have it already
    private static String getAppName(String packageName, int uid)
    {
        AppInfo app = Global.appListFW.get(uid);
        AppInfoExtra extra = (app == null) ? null : app.appInfoExtra.get(packageName);
        return (extra == null) ? packageName : extra.packageName;
    }

    public static void addSubnet(Builder builder)
    {
        Logs.myLog("ServiceFW - addSubnet()", 2);

        Logs.myLog("Trying to Exclude Local Subnet: " + Global.settingsSubnet, 2);

        boolean error = false;

        String[] parts2 = Global.settingsSubnet.split("/");
        int mask = 24;
        try {
            mask = Integer.parseInt(parts2[1]);
        } catch (Exception e) {
            error = true;
        }

        List<IPUtil.CIDR> listExclude = new ArrayList<>();
        // listExclude.add(new IPUtil.CIDR("10.0.0.0", 24)); // localhost
        listExclude.add(new IPUtil.CIDR(parts2[0], mask));

        Collections.sort(listExclude);


        try {
            InetAddress start = InetAddress.getByName("0.0.0.0");
            for (IPUtil.CIDR exclude : listExclude) {
                for (IPUtil.CIDR include : IPUtil.toCIDR(start, IPUtil.minus1(exclude.getStart()))) {
                    try {
                        Logs.myLog("Include: " + include.address + "/" + include.prefix, 3);
                        builder.addRoute(include.address, include.prefix);
                    } catch (Throwable ex) {
                        Logs.myLog("Include Fail: " + ex.toString(), 2);
                        error = true;
                    }
                }
                Logs.myLog("Exclude: " + exclude.getStart().getHostAddress() + "..." + exclude.getEnd().getHostAddress(), 3);
                start = IPUtil.plus1(exclude.getEnd());
                InetAddress end = InetAddress.getByName("255.255.255.255");
                for (IPUtil.CIDR include : IPUtil.toCIDR(start, IPUtil.minus1(end))) {
                    try {
                        Logs.myLog("Include: " + include.address + "/" + include.prefix, 3);
                        builder.addRoute(include.address, include.prefix);
                    } catch (Throwable ex) {
                        Logs.myLog("Include Fail: " + ex.toString(), 2);
                        error = true;
                    }
                }
            }

            if (error == true)
            {
                // safety
                Logs.myLog("Exclude Error: " + Global.settingsSubnet, 2);
                Logs.myLog("Excluding nothing!", 2);
                builder.addRoute("0.0.0.0", 0);
            } else {
                Logs.myLog("Exclude Local Subnet: " + parts2[0] + "/" + mask, 2);
            }
        } catch (UnknownHostException ex) {
            Logs.myLog("Exclude Error: " + ex.toString(), 2);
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
        if (!Global.isFirewallWanted() || !Global.settingsEnableBoot || (VpnService.prepare(Global.getContext()) != null)) {
            return; // boot() does the rest
        }
        try {
            Set<Integer> uids = new HashSet<>();
            if (openTunnel(buildVPN(uids), uids)) {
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
    // Hook to start FW from BOOT: only if it was on. If the user chose another VPN since, Android
    // would let us take it back without asking.
    //
    public static void boot(Context context) {
        Logs.myLog("ServiceFW - boot() called", 2);

        if (attend(context)) {
            return;
        }
        // It is on already if we heard this before the user unlocked the phone, or as the Always-on VPN
        if (!Global.isFirewallWanted() || Global.getFirewallState()) {
            return;
        }
        if (Global.settingsEnableBoot) {
            start(context, Global.FIREWALL_BOOT);
        } else {
            Global.setFirewallWanted(false);
        }
    }

    // Hook to replace if running and new package installed
    public static void replace(Context context) {

        Logs.myLog("ServiceFW - replace() called", 2);

        // The upgrade killed the process, so the firewall state is always off by now
        if (Global.isFirewallWanted()) {
            start(context, Global.FIREWALL_REPLACE);
        }
    }

    //
    // Start from outside the GUI, which has to be as a foreground service. Newer versions of
    // Android throw an exception if the user has not let us be the VPN, so check that first.
    //
    static boolean start(Context context, String command) {
        if (VpnService.prepare(context) != null) {
            Logs.myLog("ServiceFW - no consent to be the VPN", 1);
            notifyFirewallState(noVPN(command));
            Global.updateMyWidgets();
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
    private static boolean openTunnel(Builder builder, Set<Integer> uids) {

        boolean nameTwice = uids.equals(blockedUids) ? namedTwice : !namedTwice;
        if (nameTwice) {
            addOurselves(builder);
        }

        if (VpnService.prepare(Global.getContext()) == null)
        {
            Logs.myLog("ServiceFW - VPNService prepared.",2);
        } else {
            Logs.myLog("ServiceFW - VPNService Not prepared",1);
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
        excludedSubnet = Global.settingsSubnet;
        return true;
    }

    private void startVPN(String firewallCommand) {

        Logs.myLog("ServiceFW - startVPN()", 2);

        Set<Integer> uids = new HashSet<>();
        Builder builder = buildVPN(uids);

        // Replacing the VPN lets blocked apps out for a moment: see openTunnel()
        boolean up = Global.getFirewallState() && uids.equals(blockedUids) && Global.settingsSubnet.equals(excludedSubnet);
        if (up && !unattended) {
            Logs.myLog("ServiceFW - VPN already up to date", 2);
            return;
        }

        String errorText = "";
        try {
            up = up || openTunnel(builder, uids);
        } catch (SecurityException ex) {
            errorText = "ServiceFW - Firewall Security Exception:" + ex;
            Logs.myLog(errorText + ": " + ex, 1);
            // Logs.myLog("This is a KNOWN Android bug :-( ", 2);
        } catch (IllegalStateException ex2) {
            errorText = "ServiceFW - Firewall State Exception: " + ex2;
            Logs.myLog(errorText + ": " + ex2, 1);
        } catch (IllegalArgumentException ex3) {
            errorText = "ServiceFW - Firewall Argument Exception: " + ex3;
            Logs.myLog(errorText + ": " + ex3, 1);
        } catch (Exception ex4) {
            errorText = "ServiceFW - Firewall Argument Exception: " + ex4;
            Logs.myLog(errorText + ": " + ex4, 1);
        }

        // Sometimes the VPN will return null even when prepared.
        // this is usually when trying to claim the VPN back from another service
        // only option is to start the activity again!

        if (!up) {
            Logs.myLog("ServiceFW - VPN interface null.",2);
            // Logs.myLog("Cannot Start Firewall!" , 0);
            if (errorText.equals("")) { // if boot...
                // Another app is the VPN now, so the one we had is dead: do not say that we are on
                if (vpnInterface != null) {
                    stopVPN();
                }
                notifyFirewallState(noVPN(firewallCommand));
            } else {
                notifyFirewallState(String.format(Global.getContext().getString(R.string.notify_firewall_fail2),errorText));
            }
        } else {

            Logs.myLog("ServiceFW - Created VPN interface", 3);

            unattended = false;

            if (firewallCommand.equals(Global.FIREWALL_START)) {
                Logs.myLog("Firewall Enabled!", 1);
            }

            if (firewallCommand.equals(Global.FIREWALL_BOOT)) {
                Logs.myLog("Firewall Enabled On Boot!", 1);
            }

            if (firewallCommand.equals(Global.FIREWALL_WIDGET)) {
                Logs.myLog("Firewall Enabled By Widget!", 1);
            }

            if (firewallCommand.equals(Global.FIREWALL_QS)) {
                Logs.myLog("Firewall Enabled By Quick Panel!", 1);
            }

            if (firewallCommand.equals(Global.FIREWALL_REPLACE)) {
                Logs.myLog("Firewall Enabled By Upgrade!", 1);
            }

            if (firewallCommand.equals(Global.FIREWALL_ALWAYS_ON)) {
                Logs.myLog("Firewall Enabled By Always-on VPN!", 1);
            }

            if (firewallCommand.equals(Global.FIREWALL_RECOVER)) {
                Logs.myLog("Firewall Enabled After Termination!", 1);
            }

            if (firewallCommand.equals(Global.FIREWALL_RESTART)) {
                Logs.myLog("Firewall Restarted due to config change!", 2);
            }


            // Start a new session by creating a new thread.
            stopThread(); // the old one
            mThread = new Thread(this, getString(R.string.app_name));
            mThread.start();
            if (notificationManager != null) {
                notificationManager.cancel(100);
            }

            Global.setFirewallState(true);
            Global.setFirewallWanted(true);
        }
        sendAppBroadcast(Global.FIREWALL_STATE_CHANGE);

    }

    private static void closeTunnel()
    {
        unattended = false;
        if (vpnInterface != null)
        {
            try {
                vpnInterface.close();
            } catch (IOException e) {
                Logs.myLog("ServiceFW - Problem closing VPN interface:" + e, 2);
            }
            vpnInterface = null;
        }
    }

    // It looks for new apps while the tunnel is up
    private void stopThread()
    {
        if (mThread != null) {
            mThread.interrupt();
            mThread = null;
        }
    }

    private void closeVPN()
    {
        closeTunnel();
        stopThread();
    }

    private void stopVPN()
    {
        Logs.myLog("ServiceFW - stopVPN()", 2);

        Global.setFirewallState(false);
        closeVPN();

        if (notificationManager != null) {
            // notificationManager.cancel(100);
            // do not seem to be able to cancel foreground
            // notifications. User needs to dismiss these
            // But can replace
            sendNotificationServiceStop();
        }
        sendAppBroadcast(Global.FIREWALL_STATE_CHANGE);

    }

    @Override
    public void onRevoke() {
        Logs.myLog("ServiceFW - OnRevoke()", 2);

        // The user chose another VPN: do not take it back
        Global.setFirewallWanted(false);

        if (Global.getFirewallState() == true)
        {
            Logs.myLog("Firewall revoked by Android!", 1);
            Global.setFirewallState(false);
            notifyFirewallState(getString(R.string.notify_firewall_lost));

            // Logs.myLog("Firewall Terminated!" , 0);

            stopVPN();

        }
        super.onRevoke();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        Logs.myLog("ServiceFW - onStartCommand()", 2);

        if (intent != null) {
            String command = intent.getStringExtra("command");
            if (command != null) {
                Logs.myLog("ServiceFW - received intent: " + command, 2);

                //
                // Service NOT running - notify required
                //
                if (command.equals(Global.FIREWALL_BOOT)) {
                    Logs.myLog("ServiceFW - received boot intent", 2);
                    sendNotificationServiceStart();
                    startVPN(command);
                }
                if (command.equals(Global.FIREWALL_WIDGET)) {
                    Logs.myLog("ServiceFW - received widget intent", 2);
                    sendNotificationServiceStart();
                    startVPN(command);
                }
                if (command.equals(Global.FIREWALL_QS)) {
                    Logs.myLog("ServiceFW - received Quick Panel intent", 2);
                    sendNotificationServiceStart();
                    startVPN(command);
                }
                if (command.equals(Global.FIREWALL_REPLACE)) {
                    Logs.myLog("ServiceFW - received Replace restart intent", 2);
                    sendNotificationServiceStart();
                    startVPN(command);
                }
                //
                // GUI or Service already running - no notify required
                //
                if (command.equals(Global.FIREWALL_START)) { // Only possible via GUI
                    Logs.myLog("ServiceFW - received start intent", 2);
                    startVPN(command);
                }
                if (command.equals(Global.FIREWALL_RESTART)) {
                    Logs.myLog("ServiceFW -  received restart intent", 2);
                    startVPN(command);
                }

                if (command.equals(Global.FIREWALL_STOP)) { // close an old VPN
                    Logs.myLog("ServiceFW - received stop intent", 2);
                    Global.setFirewallWanted(false);
                    stopVPN();
                    Logs.myLog("ServiceFW - Firewall Disabled!" , 1);
                }
            } else {
                // Android starts us like this if we are the Always-on VPN
                Logs.myLog("ServiceFW - received Always-on VPN intent", 2);
                startVPN(Global.FIREWALL_ALWAYS_ON);
            }
        } else {
            // Android restarts us like this (START_STICKY) after our process was killed
            Logs.myLog("ServiceFW - received no intent", 2);
            if (Global.isFirewallWanted()) {
                startVPN(Global.FIREWALL_RECOVER);
            }
        }
        return START_STICKY;
    }


    @Override
    public void onDestroy() {
        Logs.myLog("ServiceFW - onDestroy()", 2);

        unbindService(ownBinding);

        if (Global.getFirewallState() == true) {
            Logs.myLog("Firewall destroyed by Android!", 1);
            Global.setFirewallState(false);
            notifyFirewallState(getString(R.string.notify_firewall_lost));
        }
        closeVPN();

        sendAppBroadcast(Global.FIREWALL_STATE_CHANGE);

        super.onDestroy();
    }

    public void run() {
        Logs.myLog("ServiceFW - run()", 2);

        while (!(Thread.currentThread().isInterrupted())) {
            try {
                // Sleep
                Thread.sleep(300000); // 300 secs
                // Logs.myLog("ServiceFW - Checking apps...", 2);
                Logs.myLog("ServiceFW -> run() -> Global.getAppList()", 2);
                Global.getAppList(); // restarts the VPN only if a blocked app is not in it
            } catch (InterruptedException e) {
                Logs.myLog("ServiceFW - Thread Interrupted.", 2);
                return; // actually leave the thread!!
            }
        }
    }


    private static void notifyFirewallState(String message)
    {
        Logs.myLog("ServiceFW - notifyFirewallState: " + message, 2);
        Logs.myLog(message , 1);

        Global.notificationManager.notify(555, Global.notification(Global.CHANNEL_ABORT, message)
                .setSmallIcon(Global.getFirewallState() ? R.drawable.ic_shield : R.drawable.ic_alert).build());
    }
}
