// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import java.text.Collator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Something that we can block: all the packages with the same UID. */
class AppInfo {

    /** One of the packages. */
    static class Package {
        final String name;
        final boolean enabled;

        Package(String name, boolean enabled) {
            this.name = name;
            this.enabled = enabled;
        }
    }

    // Most apps get their notifications through this one: blocking it affects the allowed apps too
    static final String PUSH_SERVICE = "com.google.android.gms";

    final int UID2;
    String name;
    int fw = Rules.ALLOWED; // see Rules
    boolean system = false;
    boolean push = false; // the PUSH_SERVICE
    boolean enabled = false;
    // By package name. Never changes once a screen can see it: a scan makes a new one
    volatile Map<String, Package> packages = new TreeMap<>();

    AppInfo(int uid) {
        UID2 = uid;
    }

    // What a new scan found
    void update(AppInfo app) {
        name = app.name;
        system = app.system;
        push = app.push;
        enabled = app.enabled;
        packages = app.packages;
    }

    // How the user wants to see the list: see sortOptionsNew
    static final int SORT_NAME = 0;
    static final int SORT_BLOCKED = 2; // these first. 1 is the allowed ones first

    static void sort(List<AppInfo> apps, int option) {
        Collator names = Collator.getInstance(); // knows that É goes with E
        apps.sort((a, b) -> {
            boolean blocked = Rules.isBlocked(a.fw);
            if ((option != SORT_NAME) && (blocked != Rules.isBlocked(b.fw))) {
                return blocked == (option == SORT_BLOCKED) ? -1 : 1;
            }
            return names.compare(a.name, b.name);
        });
    }
}
