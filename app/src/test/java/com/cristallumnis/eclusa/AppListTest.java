package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Notification;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;

import org.junit.Before;
import org.junit.Test;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowApplicationPackageManager;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/** What a scan finds, and how much work it is: the firewall can run for months without the GUI. */
@Config(shadows = AppListTest.Android.class)
public class AppListTest extends FirewallTestCase {

    private static final int CHAT = 10200;

    /** Counts what we ask, and lets something happen while a scan runs. */
    @Implements(className = "android.app.ApplicationPackageManager", isInAndroidSdk = false)
    public static class Android extends ShadowApplicationPackageManager {

        static int questions;
        static Runnable duringScan;

        @Implementation
        @Override
        public List<PackageInfo> getInstalledPackages(int flags) {
            List<PackageInfo> packages = super.getInstalledPackages(flags);
            Runnable now = duringScan;
            duringScan = null;
            if (now != null) {
                now.run();
            }
            return packages;
        }

        @Implementation
        @Override
        protected String[] getPackagesForUid(int uid) {
            questions++;
            return super.getPackagesForUid(uid);
        }
    }

    @Before
    public void noSurprises() {
        Android.duringScan = null;
    }

    private void userUninstalls(String packageName) {
        uninstall(packageName);
        packageRemoved(packageName, false);
    }

    /** It was there when the scan began. */
    @Test
    public void appThatIsUninstalledDuringAScanIsNotNew() {
        installAllowed("chat.app", CHAT);
        Global.notificationManager.cancelAll();
        Android.duringScan = () -> userUninstalls("chat.app");

        Global.getAppList();
        waitForAppList();

        assertNull(notification(Global.NOTIFICATION_NEW_APPS));
        assertNull(Global.appListFW.get(CHAT));
        assertFalse(prefs.contains("RULE-chat.app"));
    }

    /** Not an hour later, when the next scan comes. */
    @Test
    public void uninstalledAppLeavesTheListAtOnce() {
        installAllowed("chat.app", CHAT);
        installAllowed("other.app", CHAT + 1);

        userUninstalls("chat.app");
        waitForAppList();

        assertNull(Global.appListFW.get(CHAT));
        assertNotNull(Global.appListFW.get(CHAT + 1));
    }

    /** Any app can choose its own name. The lines of this notification are the names of apps. */
    @Test
    public void nameOfAnAppCannotLookLikeTwoApps() {
        installAllowed("chat.app", CHAT);

        install("evil.app", CHAT + 1, "Game\nChat\u2028Mail");
        Global.getAppList();

        assertEquals("Game Chat Mail", notificationText(Global.NOTIFICATION_NEW_APPS));
        assertEquals("Game Chat Mail", notification(Global.NOTIFICATION_NEW_APPS).extras.getString(Notification.EXTRA_BIG_TEXT));
        assertEquals("Game Chat Mail", Global.appListFW.get(CHAT + 1).name);
    }

    private List<Intent> sent() {
        return ((ShadowApplication) Shadow.extract(app)).getBroadcastIntents();
    }

    /** Each time draws all of them, with their icons. */
    @Test
    public void oneTapDrawsTheWidgetsOnce() {
        installAllowed("chat.app", CHAT);
        ServiceFW service = service();
        send(service, Global.FIREWALL_START);
        drainStartedServices();
        int before = sent().size();

        choose(CHAT);
        send(service, nextCommand());

        List<String> actions = new ArrayList<>();
        for (Intent intent : sent().subList(before, sent().size())) {
            actions.add(intent.getAction());
        }
        assertEquals(List.of(AppWidgetManager.ACTION_APPWIDGET_UPDATE), actions);
        assertTrue(ServiceFW.isBlocking(CHAT));
    }

    private void installMany(int apps) {
        for (int i = 0; i < apps; i++) {
            install("app" + i, 11000 + i, "App " + i);
        }
        Global.getAppList();
    }

    @Test
    public void scanAsksAndroidOncePerApp() {
        installMany(50);
        Android.questions = 0;

        Global.getAppList();

        assertEquals(50, Global.appListFW.size());
        assertEquals(50, Android.questions);
    }

    /** Android writes all of them each time. */
    @Test
    public void rulesOfAllAppsAreStoredInOneGo() {
        installMany(50);
        int[] stored = {0};
        Context storage = Global.storage();
        ReflectionHelpers.setStaticField(Global.class, "storage", new ContextWrapper(storage) {
            @Override
            public SharedPreferences getSharedPreferences(String name, int mode) {
                return counting(SharedPreferences.class, super.getSharedPreferences(name, mode), stored);
            }
        });
        try {
            Global.setApps(new ArrayList<>(Global.appListFW.keySet()), Rules.ALLOWED);
        } finally {
            ReflectionHelpers.setStaticField(Global.class, "storage", storage);
        }

        assertEquals(1, stored[0]);
        for (int i = 0; i < 50; i++) {
            assertEquals(Rules.ALLOWED, Rules.get(11000 + i));
            assertEquals(Rules.ALLOWED, Global.appListFW.get(11000 + i).fw);
        }
    }

    private static <T> T counting(Class<T> type, T real, int[] stored) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, arguments) -> {
            if (method.getName().equals("apply")) {
                stored[0]++;
            }
            try {
                Object result = method.invoke(real, arguments);
                return (result instanceof SharedPreferences.Editor)
                        ? counting(SharedPreferences.Editor.class, (SharedPreferences.Editor) result, stored) : result;
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }));
    }

    /** If it asks for a scan too early, none starts, and it would wait forever. */
    @Test
    public void screenCanAskForAScanAsSoonAsItHearsOfTheLast() {
        List<Boolean> canAsk = new ArrayList<>();
        ReflectionHelpers.setStaticField(Global.class, "mContext", new ContextWrapper(app) {
            @Override
            public void sendBroadcast(Intent intent) {
                if (Global.REBUILD_APPS_DONE.equals(intent.getAction())) {
                    canAsk.add(!Global.scanning);
                }
                super.sendBroadcast(intent);
            }
        });
        try {
            Global.getAppList();
        } finally {
            ReflectionHelpers.setStaticField(Global.class, "mContext", app);
        }
        ShadowLooper.idleMainLooper();

        assertEquals(List.of(true), canAsk);
    }
}
