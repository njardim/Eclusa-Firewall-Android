package com.cristallumnis.eclusa;

import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

//
// The firewall rule (AppInfo.fw) of each app, stored by package name.
//
// Not by UID, as a UID only means something on this device while the app is installed. After
// restoring a backup on another device, or reusing a UID, it belongs to a different app.
//
final class Rules {

    static final int NONE = -1;
    static final int ALLOWED = 10;
    private static final int EXPECTED = 11; // allowed, but a restored device has yet to install it
    static final int NEW_ALLOWED = 20;
    static final int NOTIFY_ALLOWED = 25; // new, and the user has yet to hear about it
    static final int BLOCKED = 30;
    static final int NEW_BLOCKED = 40;
    static final int NOTIFY_BLOCKED = 45;

    private static final String RULE = "RULE-";     // + package name
    private static final String WIDGET = "WIDGET-"; // + widget ID = package name
    private static final String INSTALLED = "settingsInstalled"; // when we were, see checkInstallation()

    private Rules() {
    }

    static boolean isBlocked(int fw) {
        return fw >= BLOCKED;
    }

    static boolean isNew(int fw) {
        return (fw != NONE) && (fw != ALLOWED) && (fw != BLOCKED);
    }

    // Packages can share a UID, and then they can only be blocked together
    static int get(int uid) {
        return get(packages(uid));
    }

    private static int get(List<String> packages) {
        SharedPreferences p = prefs();
        int fw = NONE;
        for (String packageName : packages) {
            fw = Math.max(fw, p.getInt(RULE + packageName, NONE));
        }
        return (fw == EXPECTED) ? ALLOWED : fw; // it is here
    }

    static synchronized void set(int uid, int fw) {
        store(packages(uid), fw);
    }

    static synchronized void setAll(Collection<Integer> uids, int fw) {
        List<String> packages = new ArrayList<>();
        for (int uid : uids) {
            packages.addAll(packages(uid));
        }
        store(packages, fw);
    }

    // In one go: storing them one by one would write all the rules each time
    private static void store(List<String> packages, int fw) {
        SharedPreferences p = prefs();
        SharedPreferences.Editor edit = p.edit();
        boolean changed = false;
        for (String packageName : packages) {
            if (p.getInt(RULE + packageName, NONE) != fw) {
                edit.putInt(RULE + packageName, fw);
                changed = true;
            }
        }
        if (changed) { // most scans find nothing new
            edit.apply();
        }
    }

    // The same as get(), and each package without a rule gets one: of the packages that it shares its
    // UID with, or else newRule. NONE if the app was uninstalled just now
    static synchronized int getOrAdd(int uid, int newRule) {
        List<String> packages = packages(uid);
        int fw = get(packages);
        if ((fw == NONE) && !packages.isEmpty()) {
            Logs.myLog("New App: u" + uid + " = " + newRule, 3);
            fw = newRule;
        }
        store(packages, fw);
        return fw;
    }

    // May include apps that are not installed, see removed()
    static List<String> blocked() {
        List<String> blocked = new ArrayList<>();
        for (Map.Entry<String, ?> entry : prefs().getAll().entrySet()) {
            if (entry.getKey().startsWith(RULE) && isBlocked((Integer) entry.getValue())) {
                blocked.add(entry.getKey().substring(RULE.length()));
            }
        }
        return blocked;
    }

    //
    // An app was uninstalled. Forget it, but only if it was allowed: a blocked app has to stay
    // blocked if it is installed again.
    //
    static synchronized void removed(String packageName) {
        if (!isBlocked(prefs().getInt(RULE + packageName, NONE))) {
            prefs().edit().remove(RULE + packageName).apply();
        }
    }

    // The same for the apps that went while we did not run. Not for those that a restored device
    // has yet to install
    static synchronized void forgetAllowed(Set<String> installed) {
        SharedPreferences.Editor edit = prefs().edit();
        for (Map.Entry<String, ?> entry : prefs().getAll().entrySet()) {
            if (entry.getKey().startsWith(RULE) && !isBlocked((Integer) entry.getValue())
                    && ((Integer) entry.getValue() != EXPECTED)) {
                String packageName = entry.getKey().substring(RULE.length());
                if (!installed.contains(packageName) && isGone(packageName)) {
                    edit.remove(entry.getKey());
                }
            }
        }
        edit.apply();
    }

    // Since Android 15 the phone can archive an app that is not used: it goes, but its data and its
    // icon stay, and it comes back as the same app. That can also happen during a scan, so this asks
    // for both at once
    private static boolean isGone(String packageName) {
        long flags = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM)
                ? PackageManager.MATCH_ARCHIVED_PACKAGES : 0;
        try {
            packageManager().getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags));
            return false;
        } catch (PackageManager.NameNotFoundException e) {
            return true;
        }
    }

    static void setWidget(int widgetId, int uid) {
        List<String> packages = packages(uid);
        if (!packages.isEmpty()) {
            prefs().edit().putString(WIDGET + widgetId, packages.get(0)).apply();
        }
    }

    static void removeWidget(int widgetId) {
        prefs().edit().remove(WIDGET + widgetId).apply();
    }

    // A new ID can be the old one of another widget, so all of them change in one go
    static void renumberWidgets(int[] oldIds, int[] newIds) {
        SharedPreferences.Editor edit = prefs().edit();
        for (int id : oldIds) {
            edit.remove(WIDGET + id);
        }
        for (int i = 0; i < newIds.length; i++) {
            edit.putString(WIDGET + newIds[i], getWidgetPackage(oldIds[i]));
        }
        edit.apply();
    }

    // The app of a widget, or null
    static String getWidgetPackage(int widgetId) {
        return prefs().getString(WIDGET + widgetId, null);
    }

    // Its UID, or NONE if it is gone
    static int getWidget(int widgetId) {
        String packageName = getWidgetPackage(widgetId);
        if (packageName != null) {
            try {
                return packageManager().getPackageUid(packageName, 0);
            } catch (PackageManager.NameNotFoundException e) {
                Logs.myLog("Widget app not installed: " + packageName, 4);
            }
        }
        return NONE;
    }

    //
    // Is this another installation than the one that stored the rules? Then they were restored
    // from a backup, maybe of another phone. This one has other system apps: they are not new,
    // but do not have a rule yet. And it may have yet to install the apps of the user.
    //
    static synchronized void checkInstallation() {
        SharedPreferences.Editor edit = prefs().edit();
        long installed = self().firstInstallTime;
        if (prefs().getLong(INSTALLED, installed) != installed) {
            edit.putBoolean("settingsFirstRun", true);
            edit.remove("settingsAlwaysOnAsked"); // Android does not restore that option
            for (Map.Entry<String, ?> entry : prefs().getAll().entrySet()) {
                if (entry.getKey().startsWith(RULE) && ((Integer) entry.getValue() == ALLOWED)) {
                    edit.putInt(entry.getKey(), EXPECTED); // until get() finds it
                }
            }
        }
        edit.putLong(INSTALLED, installed).apply();
    }

    static PackageInfo self() {
        try {
            return packageManager().getPackageInfo(Global.getContext().getPackageName(), 0);
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e); // we are installed
        }
    }

    static List<String> packages(int uid) {
        String[] names = packageManager().getPackagesForUid(uid);
        return (names == null) ? Collections.emptyList() : Arrays.asList(names);
    }

    private static PackageManager packageManager() {
        return Global.getContext().getPackageManager();
    }

    private static SharedPreferences prefs() {
        return Global.prefs();
    }
}
