package net.stargw.karma;

import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.preference.PreferenceManager;

import java.util.ArrayList;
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
    static final int BLOCKED = 30; // or above, see AppInfo.fw

    private static final String RULE = "RULE-";     // + package name
    private static final String WIDGET = "WIDGET-"; // + widget ID = package name
    private static final String INSTALLED = "settingsInstalled"; // when we were, see isRestored()

    private Rules() {
    }

    // Packages can share a UID, and then they can only be blocked together
    static int get(int uid) {
        SharedPreferences p = prefs();
        int fw = NONE;
        for (String packageName : packages(uid)) {
            fw = Math.max(fw, p.getInt(RULE + packageName, NONE));
        }
        return fw;
    }

    static synchronized void set(int uid, int fw) {
        SharedPreferences p = prefs();
        SharedPreferences.Editor edit = p.edit();
        boolean changed = false;
        for (String packageName : packages(uid)) {
            if (p.getInt(RULE + packageName, NONE) != fw) {
                edit.putInt(RULE + packageName, fw);
                changed = true;
            }
        }
        if (changed) {
            edit.apply();
        }
    }

    // Give a new package the rule of the packages that it shares its UID with
    static synchronized int share(int uid) {
        int fw = get(uid);
        if (fw != NONE) {
            set(uid, fw);
        }
        return fw;
    }

    // May include apps that are not installed, see forgetAllowed()
    static List<String> blocked() {
        List<String> blocked = new ArrayList<>();
        for (Map.Entry<String, ?> entry : prefs().getAll().entrySet()) {
            if (entry.getKey().startsWith(RULE) && (Integer) entry.getValue() >= BLOCKED) {
                blocked.add(entry.getKey().substring(RULE.length()));
            }
        }
        return blocked;
    }

    //
    // Forget the apps that are gone, but only if they were allowed. A blocked app has to stay
    // blocked if it is installed again, or if a restored device has yet to install it.
    //
    static synchronized void forgetAllowed(Set<String> installed) {
        SharedPreferences.Editor edit = prefs().edit();
        for (Map.Entry<String, ?> entry : prefs().getAll().entrySet()) {
            if (entry.getKey().startsWith(RULE) && (Integer) entry.getValue() < BLOCKED
                    && !installed.contains(entry.getKey().substring(RULE.length()))) {
                edit.remove(entry.getKey());
            }
        }
        edit.apply();
    }

    static void setWidget(int widgetId, int uid) {
        List<String> packages = packages(uid);
        if (!packages.isEmpty()) {
            prefs().edit().putString(WIDGET + widgetId, packages.get(0)).apply();
        }
    }

    // The UID of the app on a widget, or NONE
    static int getWidget(int widgetId) {
        String packageName = prefs().getString(WIDGET + widgetId, null);
        if (packageName != null) {
            try {
                return packageManager().getApplicationInfo(packageName, 0).uid;
            } catch (PackageManager.NameNotFoundException e) {
                Logs.myLog("Widget app not installed: " + packageName, 4);
            }
        }
        return NONE;
    }

    //
    // Up to v66 rules and widgets were stored by UID, as "FW-<uid>" and "W-<widget ID>".
    // Up to v60 the rule was just a boolean.
    //
    static void migrate() {
        SharedPreferences.Editor edit = prefs().edit();
        PackageInfo self = self();
        boolean trusted = !isRestored(self);
        if (!trusted) {
            // This phone has other system apps. They are not new, but do not have a rule
            edit.putBoolean("settingsFirstRun", true);
        }
        edit.putLong(INSTALLED, self.firstInstallTime);
        for (Map.Entry<String, ?> entry : prefs().getAll().entrySet()) {
            String key = entry.getKey();
            if (key.matches("FW-\\d+")) {
                if (trusted) {
                    Object fw = entry.getValue();
                    if (fw instanceof Boolean) {
                        fw = (Boolean) fw ? BLOCKED : ALLOWED;
                    }
                    for (String packageName : packages(Integer.parseInt(key.substring(3)))) {
                        edit.putInt(RULE + packageName, (Integer) fw);
                    }
                }
                edit.remove(key);
            } else if (key.matches("W-\\d+")) {
                List<String> packages = packages((Integer) entry.getValue());
                if (trusted && !packages.isEmpty()) {
                    edit.putString(WIDGET + key.substring(2), packages.get(0));
                }
                edit.remove(key);
            }
        }
        edit.apply();
    }

    // Is this another installation than the one that stored the rules? Then they were restored
    // from a backup, maybe of another phone. Versions up to v66 did not store when they were
    // installed, but if this one was never upgraded they cannot have run here.
    private static boolean isRestored(PackageInfo self) {
        if (prefs().contains(INSTALLED)) {
            return prefs().getLong(INSTALLED, 0) != self.firstInstallTime;
        }
        return self.firstInstallTime == self.lastUpdateTime;
    }

    private static PackageInfo self() {
        try {
            return packageManager().getPackageInfo(Global.getContext().getPackageName(), 0);
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e); // we are installed
        }
    }

    private static List<String> packages(int uid) {
        List<String> packages = new ArrayList<>();
        String[] names = packageManager().getPackagesForUid(uid);
        if (names != null) {
            Collections.addAll(packages, names);
        }
        return packages;
    }

    private static PackageManager packageManager() {
        return Global.getContext().getPackageManager();
    }

    private static SharedPreferences prefs() {
        return PreferenceManager.getDefaultSharedPreferences(Global.getContext());
    }
}
