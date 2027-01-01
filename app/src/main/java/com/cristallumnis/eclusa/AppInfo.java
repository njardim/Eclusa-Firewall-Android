// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import java.text.CollationKey;
import java.text.Collator;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

    final int uid;
    String name;
    int fw = Rules.ALLOWED; // see Rules
    boolean system = false;
    boolean push = false; // the PUSH_SERVICE
    boolean enabled = false;
    long updated = 0; // when a package was last installed or upgraded
    // By package name. Never changes once a screen can see it: a scan makes a new one
    volatile Map<String, Package> packages = new TreeMap<>();

    AppInfo(int uid) {
        this.uid = uid;
    }

    // What a new scan found
    void update(AppInfo app) {
        name = app.name;
        fw = app.fw;
        system = app.system;
        push = app.push;
        enabled = app.enabled;
        updated = app.updated;
        packages = app.packages;
    }

    // The package with the icon for all of them, or null if they do not have one
    String iconPackage() {
        if (push) {
            return PUSH_SERVICE;
        }
        Set<String> names = packages.keySet();
        return (names.size() == 1) ? names.iterator().next() : null;
    }

    // How the user wants to see the list: see sortOptionsNew
    static final int SORT_NAME = 0;
    static final int SORT_BLOCKED = 2; // these first. 1 is the allowed ones first

    // A scan can change the names and the rules at any time, and sorting must not see that. So it
    // gets the names, and looks at each rule once
    static void sort(List<AppInfo> apps, Map<AppInfo, String> names, int option) {
        Collator collator = Collator.getInstance(); // knows that É goes with E
        Map<AppInfo, CollationKey> keys = new HashMap<>();
        Set<AppInfo> last = new HashSet<>();
        for (AppInfo app : apps) {
            keys.put(app, collator.getCollationKey(names.get(app)));
            if ((option != SORT_NAME) && (Rules.isBlocked(app.fw) != (option == SORT_BLOCKED))) {
                last.add(app);
            }
        }
        apps.sort(Comparator.comparing(last::contains).thenComparing(keys::get));
    }
}
