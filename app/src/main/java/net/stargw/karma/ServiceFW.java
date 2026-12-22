package net.stargw.karma;


import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.BitmapFactory;
import android.net.VpnService;
import android.os.Build;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.preference.PreferenceManager;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;


public class ServiceFW extends VpnService implements Runnable {

    private static final String TAG = "KarmaLog";

    private Thread mThread;

    static ParcelFileDescriptor vpnInterface = null;

    private static final String VPN_ADDRESS = "10.6.6.6";

    // What the running VPN was created with
    private static Set<Integer> blockedUids = Collections.emptySet();
    private static String excludedSubnet = "";

    // If the new VPN names the same apps as the old one, Android keeps the UIDs of the old one.
    // But an app that is installed again has another UID, and would not be blocked. So the list
    // has to differ when the UIDs do: naming ourselves twice does that, and blocks nothing more.
    private static boolean namedTwice = false;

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
    // Notification required to start a foreground service in Oreo+
    //
    public void sendNotificationServiceStart(String message) {

        Logs.myLog("ServiceFW - sendNotificationServiceStart(): " + message, 2);

        notificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);

        int icon = R.drawable.ic_lock_idle_lock2;

        PendingIntent pIntent = PendingIntent.getActivity(this, 0,
                new Intent(this, ActivityMain.class), PendingIntent.FLAG_UPDATE_CURRENT);

        // For Oreo+
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel notificationChannel = Global.createNotificationChannel("FW1","Non-GUI FW Start/Stop Alert");

            Notification n = new Notification.Builder(this, notificationChannel.getId())
                    .setContentTitle(Global.getContext().getString(R.string.app_name))
                    .setContentText(message)
                    .setSmallIcon(icon)
                    .setAutoCancel(true)
                    .setLargeIcon(BitmapFactory.decodeResource(getResources(), R.drawable.fw7))
                    .setContentIntent(pIntent).build();

            startForeground(100, n);
            // Log.w(TAG, "foreground notification");
        } else {
            /*
            Notification n = new Notification.Builder(this)
                    .setContentTitle(Global.getContext().getString(R.string.app_name))
                    .setContentText(message)
                    .setSmallIcon(icon)
                    .setAutoCancel(true)
                    .setLargeIcon(BitmapFactory.decodeResource(getResources(), R.drawable.fw7))
                    .setContentIntent(pIntent).build();
            notificationManager.notify(100, n);
            */
        }

    }

    //
    // We cannot cancel a service notification so replace it
    //
    void sendNotificationServiceStop(String message) {

        Logs.myLog("ServiceFW - sendNotificationServiceStop(): " + message, 2);

        int icon = R.drawable.ic_lock_idle_lock2;

        PendingIntent pIntent = PendingIntent.getActivity(this, 0,
                new Intent(this, ActivityMain.class), PendingIntent.FLAG_UPDATE_CURRENT);

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {

            NotificationChannel notificationChannel = Global.createNotificationChannel("FW1", "Non-GUI FW Start/Stop Alert");

            Notification n =
                new Notification.Builder(this, notificationChannel.getId())
                    .setContentTitle(Global.getContext().getString(R.string.app_name))
                    .setContentText(message)
                    .setSmallIcon(icon)
                    .setAutoCancel(true)
                    .setLargeIcon(BitmapFactory.decodeResource(getResources(), R.drawable.fw7))
                    .setContentIntent(pIntent).build();

            notificationManager.notify(100, n);

        } else {
            /*
            Notification n = new Notification.Builder(this)
                    .setContentTitle(Global.getContext().getString(R.string.app_name))
                    .setContentText(message)
                    .setSmallIcon(icon)
                    .setAutoCancel(true)
                    .setLargeIcon(BitmapFactory.decodeResource(getResources(), R.drawable.fw7))
                    .setContentIntent(pIntent).build();
            notificationManager.notify(100, n);
            */
        }

    }


    private void sendAppBroadcast(String message) {

        Logs.myLog("ServiceFW - sendAppBroadcast(): " + message, 2);

        Intent broadcastIntent = new Intent();
        broadcastIntent.setAction(message);

        sendBroadcast(broadcastIntent);

        Global.updateMyWidgets();

    }

    static boolean isBlocking(int uid)
    {
        return blockedUids.contains(uid);
    }

    // Also puts the UIDs that this VPN will block in uids
    private Builder buildVPN(Set<Integer> uids)
    {
        Logs.myLog("ServiceFW - buildVPN()", 2);

        Builder builder = new Builder();

        builder.setSession(getString(R.string.app_name));

        // VPN address
        builder.addAddress(VPN_ADDRESS, 32); // could be a prob??
        builder.addAddress("fd00:1:fd00:1:fd00:1:fd00:1", 128);

        // Without a DNS server Android sends the queries of blocked apps to the normal network.
        // Nothing listens on our own address, and an excluded subnet cannot route it elsewhere.
        builder.addDnsServer(VPN_ADDRESS);

        SharedPreferences p = PreferenceManager.getDefaultSharedPreferences(Global.getContext());
        Global.settingsSubnet = p.getString("settingsSubnet", "");

        // Add an IPv4 subnet
        if (Global.settingsSubnet != "")
        {
            addSubnet(builder);
        } else {
            builder.addRoute("0.0.0.0", 0);
        }

        // IPv6
        builder.addRoute("0:0:0:0:0:0:0:0", 0);

        // Add our app to make sure at least one app is blocked. With none, Android blocks them all
        addOurselves(builder);
        uids.add(getApplicationInfo().uid);

        // Straight from the stored rules: the app list may not be ready yet, and building it
        // takes too long to wait for here.
        List<String> blocked = Rules.blocked();

        Logs.myLog("Start VPN with number of blocked apps = " + blocked.size(), 1);

        for (String packageName : blocked) {
            // App is firewalled by package name, but in reality it is by UID
            try {
                int uid = getPackageManager().getApplicationInfo(packageName, 0).uid;
                builder.addAllowedApplication(packageName);
                uids.add(uid);
                Logs.myLog("Block App: " + getAppName(packageName, uid) + " [" + packageName + "] u" + uid, 1);
            } catch (PackageManager.NameNotFoundException e) {
                Logs.myLog("Blocked App not installed: " + packageName, 2);
            }
        }
        return builder;
    }

    private void addOurselves(Builder builder)
    {
        try {
            builder.addAllowedApplication(getPackageName());
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e); // we are installed
        }
    }

    // The name from the app list, if we have it already
    private String getAppName(String packageName, int uid)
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


    // Hook to start FW from BOOT
    public static void boot(Context context) {
        Intent serviceIntent = new Intent(context, ServiceFW.class);
        serviceIntent.putExtra("command", Global.FIREWALL_BOOT);

        Logs.myLog("ServiceFW - boot() called", 2);

        // Log.w(TAG, "ServiceFW - boot() called");

        ContextCompat.startForegroundService(context, serviceIntent);
    }

    // Hook to replace if running and new package installed
    public static void replace(Context context) {

        Logs.myLog("ServiceFW - replace() called", 2);

        // The upgrade killed the process, so the firewall state is always off by now
        if (Global.isFirewallWanted()) {
            Intent serviceIntent = new Intent(context, ServiceFW.class);
            serviceIntent.putExtra("command", Global.FIREWALL_REPLACE);

            ContextCompat.startForegroundService(context, serviceIntent);
        }
    }

    private void startVPN(String firewallCommand) {

        Logs.myLog("ServiceFW - startVPN()", 2);

        Set<Integer> uids = new HashSet<>();
        Builder builder = buildVPN(uids);

        // Replacing the VPN lets blocked apps out for a moment: see below
        if (Global.getFirewallState() && uids.equals(blockedUids) && Global.settingsSubnet.equals(excludedSubnet)) {
            Logs.myLog("ServiceFW - VPN already up to date", 2);
            return;
        }

        boolean nameTwice = uids.equals(blockedUids) ? namedTwice : !namedTwice;
        if (nameTwice) {
            addOurselves(builder);
        }

        if (VpnService.prepare(this) == null)
        {
            Logs.myLog("ServiceFW - VPNService prepared.",2);
        } else {
            Logs.myLog("ServiceFW - VPNService Not prepared",1);
        }

        // An old VPN stays up until the new one has replaced it. Closing it first would let
        // every blocked app out in between. If the new one fails we still have the old one.
        // There is still a short gap: Android 17 removes the rules of the old VPN just before it
        // adds those of the new one. Nothing we can do about that, except not replacing it.
        ParcelFileDescriptor newInterface = null;

        String errorText = "";
        try {
            newInterface = builder.establish();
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

        if (newInterface == null) {
            Logs.myLog("ServiceFW - VPN interface null.",2);
            // Logs.myLog("Cannot Start Firewall!" , 0);
            if (errorText.equals("")) { // if boot...
                // Another app is the VPN now, so the one we had is dead: do not say that we are on
                if (vpnInterface != null) {
                    stopVPN();
                }
                if (firewallCommand.equals(Global.FIREWALL_BOOT)) {
                    notifyFirewallState(Global.getContext().getString(R.string.notify_firewall_fail3));
                } else if (firewallCommand.equals(Global.FIREWALL_RECOVER)) {
                    notifyFirewallState(Global.getContext().getString(R.string.notify_firewall_fail4));
                } else {
                    notifyFirewallState(Global.getContext().getString(R.string.notify_firewall_fail1));
                }
            } else {
                notifyFirewallState(String.format(Global.getContext().getString(R.string.notify_firewall_fail2),errorText));
            }
        } else {

            Logs.myLog("ServiceFW - Created VPN interface", 3);

            closeVPN();
            vpnInterface = newInterface;
            blockedUids = uids;
            namedTwice = nameTwice;
            excludedSubnet = Global.settingsSubnet;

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


            // Stop the previous session by interrupting the thread.
            if (mThread != null) {
                mThread.interrupt();
            }

            // Start a new session by creating a new thread.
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

    private void closeVPN()
    {
        if (vpnInterface != null)
        {
            try {
                vpnInterface.close();
            } catch (IOException e) {
                e.printStackTrace();
                Logs.myLog("ServiceFW - Problem closing VPN interface:" + e, 2);
            }
            vpnInterface = null;
        }
    }

    private void stopVPN()
    {
        Logs.myLog("ServiceFW - stopVPN()", 2);

        Global.setFirewallState(false);
        closeVPN();
        // Stop the previous session by interrupting the thread.
        if (mThread != null) {
            mThread.interrupt();
            mThread = null;
        }

        // STEVE -  dismiss notifications
        // Cancel the notifications
        if (notificationManager != null) {
            // notificationManager.cancel(100);
            // do not seem to be able to cancel foreground
            // notifications. User needs to dismiss these
            // But can replace
            sendNotificationServiceStop("Karma Firewall Stopped");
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
            notifyFirewallState("Firewall revoked by Android!");

            Global.setFirewallState(false);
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
                    sendNotificationServiceStart("Started on Boot");
                    startVPN(command);
                }
                if (command.equals(Global.FIREWALL_WIDGET)) {
                    Logs.myLog("ServiceFW - received widget intent", 2);
                    sendNotificationServiceStart("Started by Widget");
                    startVPN(command);
                }
                if (command.equals(Global.FIREWALL_QS)) {
                    Logs.myLog("ServiceFW - received Quick Panel intent", 2);
                    sendNotificationServiceStart("Started by Quick Panel");
                    startVPN(command);
                }
                if (command.equals(Global.FIREWALL_REPLACE)) {
                    Logs.myLog("ServiceFW - received Replace restart intent", 2);
                    sendNotificationServiceStart("Restarted by Replace Install");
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
                if (command.equals(Global.FIREWALL_STATUS)) {
                    Logs.myLog("ServiceFW - received status intent. Status: " + Global.getFirewallState(), 2);
                    if (vpnInterface == null) {
                        Global.setFirewallState(false);
                    } else {
                        Global.setFirewallState(true);
                    }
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
            notifyFirewallState("Firewall destroyed by Android!");
        }
        Global.setFirewallState(false);

        sendAppBroadcast(Global.FIREWALL_STATE_CHANGE);

        Global.updateMyWidgets();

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


    private void notifyFirewallState(String message)
    {

        Logs.myLog("ServiceFW - notifyFirewallState: " + message, 2);

        Intent intent = new Intent(this, ActivityMain.class);
        // use System.currentTimeMillis() to have a unique ID for the pending intent
        // PendingIntent pIntent = PendingIntent.getActivity(this, (int) System.currentTimeMillis(), intent, 0);

        PendingIntent pIntent = PendingIntent.getActivity(this, 0,
                new Intent(this, ActivityMain.class), PendingIntent.FLAG_UPDATE_CURRENT);

        Logs.myLog(message , 1);

        int icon = R.drawable.alert;
        if(Global.getFirewallState()) {
            icon = R.drawable.ic_lock_idle_lock2;
        }

        if (Build.VERSION.SDK_INT >= 26) {

            NotificationChannel notificationChannel = Global.createNotificationChannel("FW3", "FW Abort Alert");

            Notification n = new Notification.Builder(this, notificationChannel.getId())
                    .setContentTitle(Global.getContext().getString(R.string.app_name))
                    .setContentText(message)
                    .setSmallIcon(icon)
                    .setAutoCancel(true)
                    .setLargeIcon(BitmapFactory.decodeResource(getResources(), R.drawable.fw7))
                    .setContentIntent(pIntent).build();

            notificationManager.notify(555, n);

        } else {
            Notification n = new Notification.Builder(this)
                    .setContentTitle(Global.getContext().getString(R.string.app_name))
                    .setContentText(message)
                    .setSmallIcon(icon)
                    .setLargeIcon(BitmapFactory.decodeResource(getResources(), R.drawable.fw7))
                    .setAutoCancel(true)
                    .setContentIntent(pIntent).build();

            notificationManager.notify(555, n);

        }

    }


}
