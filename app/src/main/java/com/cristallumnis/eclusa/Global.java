// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.app.AlertDialog;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.WallpaperManager;
import android.appwidget.AppWidgetManager;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.LocaleList;
import android.os.Looper;
import android.os.UserManager;
import android.preference.PreferenceManager;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class Global extends Application {

    private static Context mContext;
    private static Context storage;

    // Every app that uses the Internet, by UID. The screens need it, but the firewall does not
    static final Map<Integer, AppInfo> appListFW = new ConcurrentHashMap<>();

    static volatile boolean scanning = false; // see getAppList()
    private static final Object appListLock = new Object();
    private static boolean appListOutdated = false; // an app was installed: scan (again)

    // How far the scan is, see AppListDialog
    static volatile int packageMax = 0;
    static volatile int packageCurrent = 0;

    static final String CHANNEL_START_STOP = "FW1";
    static final String CHANNEL_NEW_APPS = "FW2";
    static final String CHANNEL_ABORT = "FW3";
    static final int NOTIFICATION_ON = 100;
    static final int NOTIFICATION_OFF = 101;
    static final int NOTIFICATION_NEW_APPS = 200;
    static final int NOTIFICATION_PROBLEM = 555;
    static NotificationManager notificationManager;
    private LocaleList languages; // that our notifications are in

    // In dp. The list shows many icons and keeps them, so they are not bigger than what it shows: see
    // activity_apps_row.xml. A widget can be of any size
    static final int ICON_IN_LIST = 48;
    static final int ICON = 108; // the size of an adaptive icon

    private static volatile boolean firewallState = false;

    // Settings that the user can change
    static boolean settingsEnableBoot = true;
    static int settingsLogLevel = 0;
    static boolean settingsEnableLogcat = false;

    static final String HELP_URL = "https://github.com/njardim/Eclusa-Firewall-Android#readme";

    static final String REBUILD_APPS_DONE = "com.cristallumnis.eclusa.REBUILD_GUI_APP_LIST";
    static final String FIREWALL_STATE_CHANGE = "com.cristallumnis.eclusa.FIREWALL_STATE_CHANGE";

    // What the service has to do, and why
    static final String FIREWALL_START = "fw_start";
    static final String FIREWALL_RESTART = "fw_restart";
    static final String FIREWALL_BOOT = "fw_boot";
    static final String FIREWALL_REPLACE = "fw_replace";
    static final String FIREWALL_QS = "fw_start_qs";
    static final String FIREWALL_WIDGET = "fw_widget";
    static final String FIREWALL_ALWAYS_ON = "fw_always_on";
    static final String FIREWALL_RECOVER = "fw_recover";
    static final String FIREWALL_STOP = "fw_stop";

    @Override
    public void onCreate() {
        super.onCreate();
        mContext = this;
        storage = createDeviceProtectedStorageContext();
        notificationManager = getSystemService(NotificationManager.class);

        getSettings();
        if (isFirewallWanted() && wasForceStopped()) {
            setAskFirst(true);
        }

        // Before anything else: other apps may be waiting to start
        if (isFirstStartSinceBoot()) {
            ServiceFW.phoneStarted();
        }

        createNotificationChannels();

        // The firewall starts before the user unlocks the phone, and the rest has to wait for that
        if (!isUserUnlocked()) {
            registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    unlocked();
                }
            }, new IntentFilter(Intent.ACTION_USER_UNLOCKED));
        }

        // Android does not send this to receivers in the manifest
        IntentFilter packages = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        packages.addAction(Intent.ACTION_PACKAGE_REMOVED);
        packages.addDataScheme("package");
        registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String packageName = intent.getData().getSchemeSpecificPart();
                boolean upgraded = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false); // then we get both
                if (Intent.ACTION_PACKAGE_ADDED.equals(intent.getAction())) {
                    checkNewApp(packageName, upgraded);
                } else if (!upgraded) {
                    Rules.removed(packageName);
                    appListChanged();
                }
            }
        }, packages);

        // The names in our widgets have to stay readable
        WallpaperManager.getInstance(this).addOnColorsChangedListener(
                (colors, which) -> updateMyWidgets(), new Handler(Looper.getMainLooper()));

        Logs.myLog("Global - onCreate()", 2);

        unlocked();
    }

    // The user can change the language while we run. Our screens start again, but not what Android shows for us
    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (configuration.getLocales().equals(languages)) {
            return;
        }
        createNotificationChannels();
        appListChanged(); // the apps have other names now. It updates the widgets too
        for (StatusBarNotification shown : notificationManager.getActiveNotifications()) {
            if (shown.getId() == NOTIFICATION_ON) { // the only one that stays
                notificationManager.notify(NOTIFICATION_ON, notificationOn());
            }
        }
    }

    private static boolean isUserUnlocked() {
        return mContext.getSystemService(UserManager.class).isUserUnlocked();
    }

    // Android counts how often the phone has started
    private static boolean isFirstStartSinceBoot() {
        int boot = Settings.Global.getInt(mContext.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
        if (prefs().getInt("lastBoot", -1) == boot) {
            return false;
        }
        prefs().edit().putInt("lastBoot", boot).apply();
        return true;
    }

    // Also called if the user has yet to unlock the phone
    private static void unlocked() {
        if (isUserUnlocked()) {
            Rules.checkInstallation();
            getAppListBackground();
        }
    }

    static Context getContext() {
        return mContext;
    }

    //
    // Where we store the settings, the rules and the log. After the phone starts, Android cannot
    // read the normal storage of an app until the user unlocks the phone. It can read this one,
    // so the firewall does not have to wait.
    //
    static Context storage() {
        return storage;
    }

    static SharedPreferences prefs() {
        return PreferenceManager.getDefaultSharedPreferences(storage);
    }

    static void getSettings() {
        SharedPreferences p = prefs();
        settingsEnableBoot = p.getBoolean("settingsFirewallOnBoot", true);
        settingsLogLevel = p.getInt("settingsLogLevel", 0);
        settingsEnableLogcat = p.getBoolean("settingsEnableLogcat", false);
    }

    // Only stored if the user chooses it
    static void setEnableBoot(boolean enable) {
        settingsEnableBoot = enable;
        prefs().edit().putBoolean("settingsFirewallOnBoot", enable).apply();
    }

    // The network that blocked apps can use, such as 192.168.1.0/24, or "" for none
    static String getSubnet() {
        return prefs().getString("settingsSubnet", "");
    }

    static void setSubnet(String subnet) {
        prefs().edit().putString("settingsSubnet", subnet).apply();
        restartFirewall();
    }

    // Unless the user turned it off, only the user can let a new app out
    static boolean blocksNewApps() {
        return prefs().getInt("settingsAutoFW", 1) == 1;
    }

    static void setBlocksNewApps(boolean blocks) {
        prefs().edit().putInt("settingsAutoFW", blocks ? 1 : 0).apply();
    }

    static boolean getFirewallState() {
        return firewallState;
    }

    static void setFirewallState(boolean state) {
        if (state == firewallState) {
            return; // it only has other rules now, and whoever changed them has updated what shows them
        }
        firewallState = state;
        Logs.myLog("Firewall state = " + state, 2);
        sendInternal(new Intent(FIREWALL_STATE_CHANGE));
        updateMyWidgets();
    }

    //
    // Does the user want the firewall on? Unlike the state above this is stored, so we can
    // bring the firewall back in a new process: after an upgrade, or after we got killed.
    //
    static boolean isFirewallWanted() {
        return prefs().getBoolean("settingsFirewallWanted", false);
    }

    static void setFirewallWanted(boolean wanted) {
        prefs().edit().putBoolean("settingsFirewallWanted", wanted).apply();
    }

    //
    // Is this our first process since a "Force stop"? That turned the firewall off, and Android did
    // not tell us if another app became the VPN since. It would even let us take that back.
    //
    private static boolean wasForceStopped() {
        return (mContext.getApplicationInfo().flags & ApplicationInfo.FLAG_STOPPED) != 0;
    }

    // Only the user can turn the firewall on now: the main screen asks
    static boolean isAskFirst() {
        return prefs().getBoolean("settingsAskFirst", false);
    }

    static void setAskFirst(boolean ask) {
        prefs().edit().putBoolean("settingsAskFirst", ask).apply();
    }

    //
    // Broadcasts between our own screens, service and widgets. Without the package Android 14
    // does not deliver them to receivers that are not exported, and other apps could read them.
    //
    static void sendInternal(Intent intent) {
        mContext.sendBroadcast(intent.setPackage(mContext.getPackageName()));
    }

    static void registerInternal(Context context, BroadcastReceiver receiver, IntentFilter filter) {
        context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
    }

    // Each widget class gets this once, and then updates all its widgets
    static void updateMyWidgets() {
        sendInternal(new Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE));
    }

    // The service is there already, or we are in the foreground. If not: see ServiceFW.start()
    static void sendCommand(String command) {
        mContext.startService(new Intent(mContext, ServiceFW.class).putExtra("command", command));
    }

    // Rules and settings only count once the firewall has read them
    static void restartFirewall() {
        if (getFirewallState()) {
            sendCommand(FIREWALL_RESTART);
        }
    }

    // On or off? In both cases the user has to confirm it
    static AlertDialog.Builder askAboutFirewall(Context context, Runnable start) {
        boolean on = getFirewallState();
        return new AlertDialog.Builder(context)
                .setTitle(on ? R.string.disable_firewall : R.string.enable_firewall)
                .setMessage(on ? R.string.disable_firewall_message : R.string.enable_firewall_message)
                .setPositiveButton(on ? R.string.disable : R.string.enable, (dialog, button) -> {
                    if (on) {
                        sendCommand(FIREWALL_STOP);
                    } else {
                        start.run();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null);
    }

    // The user wants to block an app in a list, or to allow it if it was blocked
    static void toggleApp(Context context, AppInfo app, Runnable done) {
        boolean blocked = Rules.isBlocked(Rules.get(app.uid));
        if (app.push && !blocked) {
            askToBlockPushService(context, app.uid, app.name, done).show();
        } else {
            setApp(app.uid, !blocked);
            done.run();
        }
    }

    // This affects other apps too, so ask first
    static AlertDialog.Builder askToBlockPushService(Context context, int uid, CharSequence name, Runnable done) {
        return askAboutApp(context, uid, done)
                .setTitle(R.string.dialog_warning)
                .setMessage(context.getString(R.string.push_service_block, name));
    }

    // Allow or block? Nothing changes if the user closes it, or chooses what it is already
    static AlertDialog.Builder askAboutApp(Context context, int uid, Runnable done) {
        return new AlertDialog.Builder(context)
                .setPositiveButton(R.string.dialog_block, (dialog, button) -> {
                    setApp(uid, true);
                    done.run();
                })
                .setNegativeButton(R.string.dialog_allow, (dialog, button) -> {
                    setApp(uid, false);
                    done.run();
                });
    }

    private static void setApp(int uid, boolean block) {
        if (Rules.isBlocked(Rules.get(uid)) != block) {
            setApps(Collections.singletonList(uid), block ? Rules.BLOCKED : Rules.ALLOWED);
        }
    }

    static void setApps(Collection<Integer> uids, int fw) {
        setRules(uids, fw);
        for (int uid : uids) {
            Logs.myLog("User sets u" + uid + " = " + fw, 2);
        }
        updateMyWidgets();
        restartFirewall();
    }

    // Not while a scan reads the same rules: see updateApp()
    private static synchronized void setRules(Collection<Integer> uids, int fw) {
        Rules.setAll(uids, fw);
        for (int uid : uids) {
            AppInfo app = appListFW.get(uid); // may not be ready yet
            if (app != null) {
                app.fw = fw;
            }
        }
    }

    // The user has seen that this app is new
    static void setKnown(AppInfo app) {
        if (Rules.isNew(app.fw)) {
            setRules(Collections.singletonList(app.uid), Rules.isBlocked(app.fw) ? Rules.BLOCKED : Rules.ALLOWED);
        }
    }

    //
    // The VPN only knows the UIDs that existed when it was created. A blocked app that was
    // installed later is not in it.
    //
    // Only on the main thread, like all that the service does: if the firewall is starting right
    // now, we have to wait to see which apps it blocks.
    //
    private static boolean isLeaking(int uid, int fw) {
        return getFirewallState() && Rules.isBlocked(fw) && !ServiceFW.isBlocking(uid);
    }

    private static void restartOutdatedFirewall() {
        for (AppInfo app : appListFW.values()) {
            if (isLeaking(app.uid, app.fw)) {
                restartFirewall();
                return;
            }
        }
    }

    //
    // An app was installed or upgraded. Block it now if we have to: a scan takes too long.
    //
    private static void checkNewApp(String packageName, boolean upgraded) {
        PackageInfo packageInfo;
        try {
            packageInfo = mContext.getPackageManager().getPackageInfo(packageName, PackageManager.GET_PERMISSIONS);
        } catch (PackageManager.NameNotFoundException e) {
            Logs.myLog("New app is gone already: " + packageName, 2);
            return;
        }
        if (!usesInternet(packageInfo)) {
            return;
        }

        int uid = packageInfo.applicationInfo.uid;
        if (isLeaking(uid, getRule(uid))) {
            Logs.myLog("New app has to be blocked: " + packageName, 2);
            restartFirewall();
        }

        // The scan does the rest: the app list, the notification and the widgets. If one was faster
        // than this, it can have found the app with the rule of before it was removed
        AppInfo app = appListFW.get(uid);
        if (!upgraded || (app == null) || !app.packages.containsKey(packageName)) {
            appListChanged();
        }
    }

    // A scan that is on its way already can have missed it, and then we need another one
    private static void appListChanged() {
        synchronized (appListLock) {
            appListOutdated = true;
        }
        getAppListBackground();
    }

    // The rule of an app. If it is new it gets one. NONE if it was uninstalled just now
    private static synchronized int getRule(int uid) {
        int newRule;
        if (prefs().getBoolean("settingsFirstRun", true)) {
            newRule = Rules.ALLOWED;
        } else {
            newRule = blocksNewApps() ? Rules.NOTIFY_BLOCKED : Rules.NOTIFY_ALLOWED;
        }
        return Rules.getOrAdd(uid, newRule);
    }

    static void getAppListBackground() {
        new Thread(Global::getAppList, "AppList").start();
    }

    static void getAppList() {
        // Android hides a lot of the apps until then, and nobody can install one
        if (!isUserUnlocked()) {
            return;
        }

        // One at a time
        synchronized (appListLock) {
            if (scanning) {
                return;
            }
            scanning = true;
            appListOutdated = false;
        }
        Logs.myLog("getAppList()...START", 2);
        Logs.checkLogSize(); // the firewall can run for months without the GUI

        List<PackageInfo> packages = mContext.getPackageManager().getInstalledPackages(PackageManager.GET_PERMISSIONS);
        packageMax = packages.size();
        packageCurrent = 0;

        Map<Integer, AppInfo> found = new HashMap<>();
        Set<String> installed = new HashSet<>();
        for (PackageInfo packageInfo : packages) {
            installed.add(packageInfo.packageName);
            if (usesInternet(packageInfo)) {
                addPackage(packageInfo, found.computeIfAbsent(packageInfo.applicationInfo.uid, AppInfo::new));
            }
            packageCurrent++;
        }
        List<String> newApps = updateAppList(found);
        Rules.forgetAllowed(installed);
        if (!newApps.isEmpty()) {
            notifyNewApps(newApps);
        }
        prefs().edit().putBoolean("settingsFirstRun", false).apply();

        mContext.getMainExecutor().execute(Global::restartOutdatedFirewall);
        Logs.myLog("getAppList()...DONE: " + appListFW.size() + " (user + system)", 2);

        boolean again;
        synchronized (appListLock) {
            scanning = false;
            again = appListOutdated;
        }
        // Not before that: a screen that asks for a scan in between would wait for one that never starts
        sendInternal(new Intent(REBUILD_APPS_DONE));
        updateMyWidgets();
        if (again) {
            getAppListBackground();
        }
    }

    // Needs a PackageInfo with GET_PERMISSIONS
    private static boolean usesInternet(PackageInfo packageInfo) {
        return (packageInfo.requestedPermissions != null)
                && Arrays.asList(packageInfo.requestedPermissions).contains(android.Manifest.permission.INTERNET);
    }

    //
    // The result of a scan, in one go: the screens can read the app list at any time, and must not
    // find half of it. Returns the names of the apps that the user has yet to hear about.
    //
    private static List<String> updateAppList(Map<Integer, AppInfo> found) {
        appListFW.keySet().retainAll(found.keySet());
        List<String> newApps = new ArrayList<>();
        for (AppInfo app : found.values()) {
            if (updateApp(app)) {
                newApps.add(app.name);
            }
        }
        return newApps;
    }

    // The screens hold on to our AppInfo objects, so we keep the ones we have
    private static synchronized boolean updateApp(AppInfo found) {
        found.fw = getRule(found.uid);
        if (found.fw == Rules.NONE) {
            appListFW.remove(found.uid); // the user uninstalled it during the scan
            return false;
        }
        boolean isNew = (found.fw == Rules.NOTIFY_ALLOWED) || (found.fw == Rules.NOTIFY_BLOCKED);
        if (isNew) {
            found.fw = Rules.isBlocked(found.fw) ? Rules.NEW_BLOCKED : Rules.NEW_ALLOWED;
            Rules.set(found.uid, found.fw);
        }
        AppInfo app = appListFW.putIfAbsent(found.uid, found);
        if (app != null) {
            app.update(found);
        }
        return isNew;
    }

    // An app as it is in the list, also if that is not ready yet. Null if the user would not find it there
    static AppInfo getApp(int uid) {
        AppInfo listed = appListFW.get(uid);
        if (listed != null) {
            return listed;
        }
        AppInfo app = new AppInfo(uid);
        for (String packageName : Rules.packages(uid)) {
            try {
                PackageInfo packageInfo = mContext.getPackageManager().getPackageInfo(
                        packageName, PackageManager.GET_PERMISSIONS);
                if (usesInternet(packageInfo)) {
                    addPackage(packageInfo, app);
                }
            } catch (PackageManager.NameNotFoundException e) {
                Logs.myLog("App is gone already: " + packageName, 2);
            }
        }
        return app.packages.isEmpty() ? null : app;
    }

    // We can only block a UID, and more than one package can have it. This one uses the Internet
    private static void addPackage(PackageInfo packageInfo, AppInfo app) {
        PackageManager packageManager = mContext.getPackageManager();
        ApplicationInfo info = packageInfo.applicationInfo;
        String packageName = info.packageName;
        // Any app can choose its own name: it must not look like the names of two
        String label = Logs.oneLine(packageManager.getApplicationLabel(info).toString());
        boolean fromSystem = isFromSystem(info);
        boolean first = app.packages.isEmpty();

        app.packages.put(packageName, new AppInfo.Package(label, info.enabled));
        app.enabled |= info.enabled;
        app.updated = Math.max(app.updated, packageInfo.lastUpdateTime);
        // The user can open some apps that came with the phone, and does not think of them as a part of it
        app.system |= (info.uid <= 1000)
                || (fromSystem && (packageManager.getLaunchIntentForPackage(packageName) == null));

        // Only the real one: anybody can use the name on a phone without it
        if (packageName.equals(AppInfo.PUSH_SERVICE) && fromSystem) {
            app.push = true;
            app.name = label;
        } else if (!app.push) {
            app.name = first ? label : "_Apps (UID " + info.uid + ")";
        }
    }

    private static boolean isFromSystem(ApplicationInfo info) {
        return (info.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
    }

    // For a list or a widget, at most size dp wide and high. Never null, also without an app
    static Bitmap getIcon(AppInfo app, int size) {
        if (app != null) {
            String packageName = app.iconPackage();
            try {
                return toBitmap((packageName == null) ? mContext.getDrawable(R.drawable.ic_apps)
                        : mContext.getPackageManager().getApplicationIcon(packageName), size);
            } catch (PackageManager.NameNotFoundException | RuntimeException | OutOfMemoryError e) {
                Logs.myLog("No icon: " + packageName + ": " + e, 2); // it is gone, or there is something wrong with it
            }
        }
        return toBitmap(mContext.getDrawable(R.drawable.ic_app), size);
    }

    //
    // Any app can have a huge icon, or a small one with a huge image in it. Android throws an
    // exception if a screen or a widget shows that, which would turn the firewall off. So we draw
    // it here, where that is allowed, and only show the result.
    //
    private static Bitmap toBitmap(Drawable drawable, int size) {
        int width = Math.max(1, drawable.getIntrinsicWidth()); // -1 = just a color
        int height = Math.max(1, drawable.getIntrinsicHeight());
        float max = size * mContext.getResources().getDisplayMetrics().density;
        float scale = Math.min(1, max / Math.max(width, height));

        Bitmap bitmap = Bitmap.createBitmap(Math.max(1, (int) (width * scale)), Math.max(1, (int) (height * scale)),
                Bitmap.Config.ARGB_8888);
        drawable.setBounds(0, 0, bitmap.getWidth(), bitmap.getHeight());
        drawable.draw(new Canvas(bitmap));
        return bitmap;
    }

    // Again if the language changes
    private void createNotificationChannels() {
        languages = getResources().getConfiguration().getLocales();
        createNotificationChannel(CHANNEL_START_STOP, R.string.channel_state);
        createNotificationChannel(CHANNEL_NEW_APPS, R.string.new_apps);
        createNotificationChannel(CHANNEL_ABORT, R.string.channel_problems);
    }

    // Android needs one, and with it the user can choose what to see
    private static void createNotificationChannel(String channelId, int channelName) {
        NotificationChannel channel = new NotificationChannel(channelId, mContext.getString(channelName),
                NotificationManager.IMPORTANCE_DEFAULT);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        notificationManager.createNotificationChannel(channel);
    }

    // What our notifications do when the user taps on them
    static PendingIntent openGUI() {
        return PendingIntent.getActivity(mContext, 0, new Intent(mContext, ActivityMain.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static Notification.Builder notification(String channelId, String text) {
        return new Notification.Builder(mContext, channelId)
                .setContentTitle(mContext.getString(R.string.app_name))
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_shield)
                .setColor(mContext.getColor(R.color.brand))
                .setAutoCancel(true)
                .setContentIntent(openGUI());
    }

    // While the firewall runs in the foreground
    static Notification notificationOn() {
        return notification(CHANNEL_START_STOP, mContext.getString(R.string.notify_firewall_on))
                .setOnlyAlertOnce(true).build();
    }

    // Replaces the one before
    static void notifyNewApps(List<String> names) {
        Logs.myLog("Notify New Apps: " + names, 2);
        notificationManager.notify(NOTIFICATION_NEW_APPS,
                notification(CHANNEL_NEW_APPS, TextUtils.join(", ", names))
                        .setContentTitle(mContext.getString(blocksNewApps() && getFirewallState()
                                ? R.string.new_apps_blocked : R.string.new_apps_found))
                        .setStyle(new Notification.BigTextStyle().bigText(TextUtils.join("\n", names))).build());
    }

    static void infoMessage(Context context, int title, String message) {
        new AlertDialog.Builder(context)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    // Not every phone has a screen or an app for everything. Say so: a crash would let the blocked apps out
    static void open(Context context, Intent intent) {
        try {
            context.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            cannotOpen(context, e);
        }
    }

    static void cannotOpen(Context context, ActivityNotFoundException e) {
        Logs.myLog("Cannot open: " + e.getMessage(), 1);
        Toast.makeText(context, R.string.cannot_open, Toast.LENGTH_LONG).show();
    }
}
