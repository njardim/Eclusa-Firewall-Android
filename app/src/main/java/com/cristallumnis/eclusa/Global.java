// Changed from the original version: see README.md
package com.cristallumnis.eclusa;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;


import android.app.Application;
import android.app.Dialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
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
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.UserManager;
import android.provider.Settings;
import android.os.Handler;
import android.os.Looper;
import android.preference.PreferenceManager;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.View.OnClickListener;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;


public class Global extends Application {

	
	private static Context mContext;
	private static Context storage;

	// This is the main one and only app list
	// This must be populated before the firewall can start
	// This must be populated before the GUI can be shown
	static Map<Integer, AppInfo> appListFW = new ConcurrentHashMap<Integer, AppInfo>();

	static volatile int appListState = 0;
	static final int APPLIST_DOING = 1;
	static final int APPLIST_DONE = 2;
	private static final Object appListLock = new Object();
	private static boolean appListOutdated = false; // an app was installed: scan (again)

	// This can only be reset by the GUI
	static volatile boolean rebuildGUIappList = true;

	// to update the GUI
	static volatile int packageMax = 0;
	static volatile int packageCurrent = 0;

	static final String CHANNEL_START_STOP = "FW1";
	static final String CHANNEL_NEW_APPS = "FW2";
	static final String CHANNEL_ABORT = "FW3";
	static NotificationManager notificationManager;

	// Settings variables
	static Boolean settingsEnableExpert;
	private static Boolean settingsFirewallStateOn = false;
	static Boolean settingsEnableBoot = true;
	static String settingsSubnet = "";
	static int settingsLoggingLevel = 0;
	static int settingsSortOption = 0;
	static Boolean settingsEnableLogcat = false;




	static final String HELP_URL = "https://github.com/njardim/karma-firewall#readme";

	static final String REBUILD_APPS_DONE = "com.cristallumnis.eclusa.REBUILD_GUI_APP_LIST";

	static final String FIREWALL_STATE_CHANGE = "com.cristallumnis.eclusa.FIREWALL_STATE_CHANGE";

	static final String TOGGLE = "com.cristallumnis.eclusa.TOGGLE";
	static final String TOGGLEAPP = "com.cristallumnis.eclusa.TOGGLEAPP";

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

		moveStorage();
		Global.getSettings();
		Logs.getLoggingLevel(); // gets level + housekeeping

		// Before anything else: other apps may be waiting to start
		if (isFirstStartSinceBoot()) {
			ServiceFW.phoneStarted();
		}

		notificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);

		createNotificationChannel(CHANNEL_START_STOP, R.string.channel_state);
		createNotificationChannel(CHANNEL_NEW_APPS, R.string.new_apps);
		createNotificationChannel(CHANNEL_ABORT, R.string.channel_problems);

		// The firewall starts before the user unlocks the phone, and the rest has to wait for that
		if (!isUserUnlocked()) {
			registerReceiver(new BroadcastReceiver() {
				@Override
				public void onReceive(Context context, Intent intent) {
					unlocked();
				}
			}, new IntentFilter(Intent.ACTION_USER_UNLOCKED));
		}

		Logs.myLog("Global - onCreate()", 2);

		// Android does not send this to receivers in the manifest
		IntentFilter newApps = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
		newApps.addDataScheme("package");
		registerReceiver(new BroadcastReceiver() {
			@Override
			public void onReceive(Context context, Intent intent) {
				checkNewApp(intent.getData().getSchemeSpecificPart());
			}
		}, newApps);

		Log.w("Eclusa", "Global - onCreate(): " + Global.settingsLoggingLevel);

		unlocked();
	}

	private static boolean isUserUnlocked()
	{
		return mContext.getSystemService(UserManager.class).isUserUnlocked();
	}

	// Android counts how often the phone has started
	private static boolean isFirstStartSinceBoot()
	{
		int boot = Settings.Global.getInt(mContext.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
		if (prefs().getInt("lastBoot", -1) == boot) {
			return false;
		}
		prefs().edit().putInt("lastBoot", boot).apply();
		return true;
	}

	// Also called if the user has yet to unlock the phone
	private static void unlocked()
	{
		if (isUserUnlocked()) {
			moveStorage();
			getSettings();
			Rules.checkInstallation();

			Logs.myLog("Global -> unlocked() -> Global.getAppListBackground()", 2);
			Global.getAppListBackground();
		}
	}

	//
	// Where we store the settings, the rules and the log. After the phone starts, Android cannot
	// read the normal storage of an app until the user unlocks the phone. It can read this one,
	// so the firewall does not have to wait.
	//
	static Context storage()
	{
		return storage;
	}

	static SharedPreferences prefs()
	{
		return PreferenceManager.getDefaultSharedPreferences(storage);
	}

	// Earlier versions used the normal storage, and a backup of one can still bring that back
	static void moveStorage()
	{
		if (!isUserUnlocked()) {
			return;
		}
		storage.moveSharedPreferencesFrom(mContext, PreferenceManager.getDefaultSharedPreferencesName(mContext));
		Logs.move(mContext, storage);
	}

	@Override
	public void onTerminate() {
		Logs.myLog("Global - onTerminate()", 2);

		super.onTerminate();
	}

	@Override
	public void onLowMemory() {
		Logs.myLog("Global - onLowMemory()", 2);

		super.onLowMemory();
	}

	public static Context getContext(){
		return mContext;
	}

	public static Boolean getFirewallState()
	{
		return settingsFirewallStateOn;
	}

	//
	// Broadcasts between our own screens, service and widgets. Without the package Android 14
	// does not deliver them to receivers that are not exported, and other apps could read them.
	//
	static void sendInternal(Intent intent)
	{
		mContext.sendBroadcast(intent.setPackage(mContext.getPackageName()));
	}

	static void registerInternal(Context context, BroadcastReceiver receiver, IntentFilter filter)
	{
		context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
	}

	public static void setFirewallState(Boolean state)
	{
		settingsFirewallStateOn = state;
		sendInternal(new Intent(Global.FIREWALL_STATE_CHANGE));

		Logs.myLog("Firewall Service sent Firewall state broadcast!", 2);

	}

	//
	// Does the user want the firewall on? Unlike the state above this is stored, so we can
	// bring the firewall back in a new process: after an upgrade, or after we got killed.
	//
	public static boolean isFirewallWanted()
	{
		return prefs().getBoolean("settingsFirewallWanted", false);
	}

	public static void setFirewallWanted(boolean wanted)
	{
		prefs().edit().putBoolean("settingsFirewallWanted", wanted).apply();
	}

	//
	// Display a popup info screen
	//
	public static void infoMessage(final Context context, String header, String message)
	{
		final Dialog info = new MessageDialog(context);

		info.setContentView(R.layout.dialog_info);
		info.setTitle(header);
		
		TextView text = (TextView) info.findViewById(R.id.infoMessage);
		text.setText(message);
		text.setGravity(Gravity.CENTER_HORIZONTAL);
		
		Button dialogButton = (Button) info.findViewById(R.id.infoButton);

		
		dialogButton.setOnClickListener(new OnClickListener() {
			// @Override
			public void onClick(View v) {
				// notificationCancel(context);
				info.cancel();
			}
		});
		

		info.show();
		Logs.myLog(header + ":" + message,3);
	}



	public static void getSettings()
	{
		SharedPreferences p = prefs();

		settingsEnableBoot = p.getBoolean("settingsFirewallOnBoot", true);
		// settingsDetailedLogs = p.getBoolean("settingsDetailedLogs", false);
		settingsLoggingLevel = p.getInt("settingsLoggingLevel", 1);
		settingsSortOption = p.getInt("settingsSortOption", 0);
		settingsSubnet = p.getString("settingsSubnet", "");
		settingsEnableLogcat = p.getBoolean("settingsEnableLogcat", false);

	}

	//
	// Only stored if the user chooses it, so not in saveSetings(). An earlier build did, as
	// "settingsEnableBoot", and then it was off for users who had never touched it.
	//
	static void setEnableBoot(boolean enable)
	{
		settingsEnableBoot = enable;
		prefs().edit().putBoolean("settingsFirewallOnBoot", enable).apply();
	}

	public static void saveSetings()
	{
		SharedPreferences p = prefs();

		p.edit().putInt("settingsLoggingLevel", settingsLoggingLevel).commit();
		p.edit().putInt("settingsSortOption", settingsSortOption).apply();
		p.edit().putString("settingsSubnet", settingsSubnet).apply();
	}





	public static void getAppListBackground()
	{
/*
		// If we are already building an app list - don't!
		if (Global.appListState == APPLIST_DOING)
		{
			Logs.myLog("Applist Build in progress...skipping", 2);
			return;
		}
*/
		// Build apps
		Thread thread = new Thread() {
			@Override
			public void run() {
				Global.getAppList();
			}
		};

		thread.start();
	}

	//
	// The VPN only knows the UIDs that existed when it was created. A blocked app that was
	// installed later is not in it.
	//
	// Only on the main thread, like the service: if the firewall is starting right now, we have
	// to wait to see which apps it blocks.
	//
	private static boolean isLeaking(int uid, int fw)
	{
		return Global.getFirewallState() && (fw >= Rules.BLOCKED) && !ServiceFW.isBlocking(uid);
	}

	// The service is there already, or we are in the foreground. If not: see ServiceFW.start()
	static void sendCommand(String command)
	{
		mContext.startService(new Intent(mContext, ServiceFW.class).putExtra("command", command));
	}

	// Rules and settings only count once the firewall has read them
	static void restartFirewall()
	{
		if (getFirewallState()) {
			sendCommand(FIREWALL_RESTART);
		}
	}

	// The user wants to block an app, or to allow it if it was blocked: from any screen or widget
	static void toggleApp(int uid)
	{
		setApps(Collections.singletonList(uid), Rules.get(uid) >= Rules.BLOCKED ? Rules.ALLOWED : Rules.BLOCKED);
	}

	// The same from a screen, where we can ask first if it affects other apps
	static void toggleApp(Context context, AppInfo app, Runnable done)
	{
		if (!app.push || (Rules.get(app.UID2) >= Rules.BLOCKED)) {
			toggleApp(app.UID2);
			done.run();
			return;
		}

		final Dialog info = new MessageDialog(context);
		info.setContentView(R.layout.dialog_confirm);
		info.setTitle(R.string.dialog_warning);
		TextView text = (TextView) info.findViewById(R.id.confirmMessage);
		text.setText(context.getString(R.string.push_service_block, app.name));
		text.setGravity(Gravity.CENTER_HORIZONTAL);
		info.findViewById(R.id.noButton).setOnClickListener(v -> info.cancel());
		info.findViewById(R.id.yesButton).setOnClickListener(v -> {
			setApps(Collections.singletonList(app.UID2), Rules.BLOCKED);
			done.run();
			info.cancel();
		});
		info.show();
	}

	static void setApps(Collection<Integer> uids, int fw)
	{
		for (int uid : uids) {
			Rules.set(uid, fw);
			AppInfo app = appListFW.get(uid); // may not be ready yet
			if (app != null) {
				app.fw = fw;
			}
			Logs.myLog("User sets u" + uid + " = " + fw, 2);
		}
		updateMyWidgets();
		restartFirewall();
	}

	private static void restartOutdatedFirewall()
	{
		for (AppInfo app : Global.appListFW.values()) {
			if (isLeaking(app.UID2, app.fw)) {
				restartFirewall();
				return;
			}
		}
	}

	//
	// An app was installed or upgraded. Block it now if we have to: a scan takes too long.
	//
	private static void checkNewApp(String packageName)
	{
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

		// The scan does the rest: the app list, the notification and the widgets
		AppInfo app = Global.appListFW.get(uid);
		if ((app == null) || !app.appInfoExtra.containsKey(packageName)) {
			synchronized (appListLock) {
				appListOutdated = true;
			}
			Logs.myLog("Global -> checkNewApp() -> Global.getAppListBackground()", 2);
			Global.getAppListBackground();
		}
	}

	// Unless the user turned it off, only the user can let a new app out
	static boolean blocksNewApps()
	{
		return prefs().getInt("settingsAutoFW", 1) == 1;
	}

	// The rule of an app. If it is new it gets one: 25 = notify, 45 = notify and block
	private static synchronized int getRule(int uid)
	{
		int fw = Rules.share(uid);
		if (fw == Rules.NONE) {
			SharedPreferences p = prefs();
			if (p.getBoolean("settingsFirstRun", true)) {
				fw = Rules.ALLOWED;
			} else {
				fw = blocksNewApps() ? 45 : 25;
			}
			Logs.myLog("New App: u" + uid + " = " + fw, 3);
			Rules.set(uid, fw);
		}
		return fw;
	}

	public static void getAppList()
	{
		Logs.myLog("getAppList()...START", 2);

		// Android hides a lot of the apps until then, and nobody can install one
		if (!isUserUnlocked()) {
			Logs.myLog("The phone is locked since it started...skipping", 2);
			return;
		}

		// If we are already building an app list - don't!
		synchronized (appListLock) {
			if (Global.appListState == APPLIST_DOING)
			{
				Logs.myLog("Applist Build in progress...skipping", 2);
				return;
			}

			Global.appListState = APPLIST_DOING;
			appListOutdated = false;
		}

		Logs.checkLogSize(); // the firewall can run for months without the GUI

		PackageInfo packageInfo;
		List<PackageInfo> packageInfoList = Global.getContext().getPackageManager().getInstalledPackages(0);

		/*
		// Package name for UID 0 returns null - we cannot firewall root
		String root = Global.getContext().getPackageManager().getNameForUid(0);
		if (root != null)
		{
			Logs.myLog("Root = " + root, 3);
		}
		*/

		Global.packageMax = packageInfoList.size();
		Global.packageCurrent = 0;
		Map<Integer, AppInfo> found = new HashMap<>();

		for (int i = 0; i < packageInfoList.size(); i++)
		{
			Global.packageCurrent = i;
			try {
				packageInfo = packageInfoList.get(i);
				// Global.appList.add(Global.getAppListApp(packageInfo));
			} catch (Exception e) {
				Logs.myLog("Cannot get package info...skipping", 3);
				continue;
			}

			getAppDetail(packageInfo, found);

			// Logs.myLog(id + "added: " + app.name + " " + appList.size(), 1);

			// Logs.myLog("-------------------", 3);
		}

		updateAppList(found);

		Logs.myLog("getAppList() = " +  Global.appListFW.size() + " (user + system)", 2);

		Set<String> installed = new HashSet<>();
		for (PackageInfo info : packageInfoList) {
			installed.add(info.packageName);
		}
		Rules.forgetAllowed(installed);

		SharedPreferences p = prefs();

		// Notify new apps
		List<String> newApps = new ArrayList<>();

		Iterator<Integer> it = Global.appListFW.keySet().iterator();

		//
		// Now we have all the apps - store their rules
		// and check for new apps
		//
		while (it.hasNext()) {
			// Get if its firewalled or not.
			int key = it.next();
			AppInfo thisApp = Global.appListFW.get(key);
			thisApp.fw = getRule(thisApp.UID2);

			//
			// Check for new Apps
			//
			if (thisApp.fw == 25)
			{
				rebuildGUIappList = true;
				Logs.myLog("Notify App: " +  thisApp.name, 3);
				newApps.add(thisApp.name);
				// Change so does not notify again, but still new
				thisApp.fw = 20;
				Rules.set(thisApp.UID2, 20);
			}
			if (thisApp.fw == 45)
			{
				rebuildGUIappList = true;
				Logs.myLog("Notify App: " +  thisApp.name, 3);
				newApps.add(thisApp.name);
				// Change so does not notify again, but still new
				thisApp.fw = 40;
				Rules.set(thisApp.UID2, 40);
			}
		}


		if (!newApps.isEmpty()) {
			notifyNewApps(newApps);
		}

		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				restartOutdatedFirewall();
			}
		});


		// Send to GUI if its listening
		sendInternal(new Intent(Global.REBUILD_APPS_DONE));

		Logs.myLog("getAppList()...DONE", 3);

		Global.updateMyWidgets();

		// Write to file?
		// writeAppListFWFile(Global.appListFW);

		p.edit().putBoolean("settingsFirstRun", false).apply();

		// Finished building - let others build appList
		boolean again;
		synchronized (appListLock) {
			Global.appListState = APPLIST_DONE;
			again = appListOutdated;
		}
		if (again) {
			Logs.myLog("getAppList() -> an app was installed meanwhile -> Global.getAppListBackground()", 2);
			Global.getAppListBackground();
		}

	}


	// Needs a PackageInfo with GET_PERMISSIONS
	private static boolean usesInternet(PackageInfo packageInfo)
	{
		return (packageInfo.requestedPermissions != null)
				&& Arrays.asList(packageInfo.requestedPermissions).contains(android.Manifest.permission.INTERNET);
	}

	//
	// The result of a scan, in one go: the screens can read the app list at any time, and must not
	// find half of it. They hold on to our AppInfo objects, so we keep the ones we have.
	//
	private static void updateAppList(Map<Integer, AppInfo> found)
	{
		for (AppInfo old : appListFW.values()) {
			if (!found.containsKey(old.UID2)) {
				Logs.myLog("App Removed: " + old.UID2 + " " + old.name, 2);
				appListFW.remove(old.UID2);
				rebuildGUIappList = true;
			}
		}

		for (AppInfo app : found.values()) {
			AppInfo old = appListFW.get(app.UID2);
			if (old == null) {
				app.fw = getRule(app.UID2);
				appListFW.put(app.UID2, app);
				rebuildGUIappList = true;
				continue;
			}
			boolean changed = !old.name.equals(app.name) || (old.system != app.system)
					|| !old.appInfoExtra.keySet().equals(app.appInfoExtra.keySet());
			old.name = app.name;
			old.system = app.system;
			old.enabled = app.enabled;
			old.push = app.push;
			old.icon = app.icon;
			old.appInfoExtra = app.appInfoExtra;
			if (changed) {
				rebuildGUIappList = true;
			}
		}
	}

	// Adds a package to the apps that a scan found, if it uses the Internet
	private static void getAppDetail(PackageInfo packageInfo, Map<Integer, AppInfo> found) {

		Logs.myLog("========= getAppDetail()", 3 );

		ApplicationInfo applicationInfo = packageInfo.applicationInfo;

		PackageManager pManager = mContext.getPackageManager();

		String packageName = packageInfo.packageName;

		int uid = applicationInfo.uid;

		Logs.myLog("Package: " + packageName + " UID = " + uid, 3 );

		boolean internet = false;
		try {
			internet = usesInternet(pManager.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS));
		} catch (Exception e) {
			Logs.myLog("Cannot get permissions: " + e, 3);
		}

		if (!internet)
		{
			// We are not interested in package
			Logs.myLog("No Internet - Ignore!", 3 );
			return;
		}

		AppInfoExtra extra = new AppInfoExtra();
		extra.packageFQDN = packageName;
		extra.packageName = pManager.getApplicationLabel(applicationInfo).toString();
		extra.packageEnabled = applicationInfo.enabled; // we care about disabled apps now

		// Is it a system apps
		boolean system = (applicationInfo.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;

		try {
			// override system app if the app has a launcher
			if (pManager.getLaunchIntentForPackage(packageName) != null)
			{
				system = false;
			}
		} catch (Exception e) {
			Logs.myLog("Cannot look for a launcher: " + e, 3);
		}

		// override system app if the app has a UID of 1000 or smaller
		if (uid <= 1000)
		{
			system = true;
		}

		// We can only block a UID, and more than one package can have it
		AppInfo app = found.get(uid);
		if (app == null) {
			app = new AppInfo();
			app.name = extra.packageName;
			app.UID2 = uid;
			app.internet = true;
			app.enabled = false;
			app.appInfoExtra = new HashMap<>();
			found.put(uid, app);
		}
		app.appInfoExtra.put(packageName, extra);
		app.enabled |= extra.packageEnabled;
		app.system |= system;

		if (packageName.equals(AppInfo.PUSH_SERVICE) && ((applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0)) {
			app.push = true; // the real one: anybody can use the name on a phone without it
			app.name = extra.packageName;
		} else if ( (app.appInfoExtra.size() > 1) && !app.push ) {
			app.name = "_Apps (UID " + uid + ")";
		}

		app.icon = getIcon(pManager, app, packageName);
	}

	//
	// For a widget. Android 17 throws an exception if its images are too big, and any app can have
	// a huge icon. 108dp is the size of an adaptive icon.
	//
	public static Bitmap drawableToBitmap (Drawable drawable) {
		int width = Math.max(1, drawable.getIntrinsicWidth()); // -1 = just a color
		int height = Math.max(1, drawable.getIntrinsicHeight());
		float max = 108 * mContext.getResources().getDisplayMetrics().density;
		float scale = Math.min(1, max / Math.max(width, height));

		if ( (scale == 1) && (drawable instanceof BitmapDrawable) ) {
			BitmapDrawable bitmapDrawable = (BitmapDrawable) drawable;
			if(bitmapDrawable.getBitmap() != null) {
				return bitmapDrawable.getBitmap();
			}
		}

		Bitmap bitmap = Bitmap.createBitmap(Math.max(1, (int) (width * scale)), Math.max(1, (int) (height * scale)),
				Bitmap.Config.ARGB_8888);

		Canvas canvas = new Canvas(bitmap);
		drawable.setBounds(0, 0, canvas.getWidth(), canvas.getHeight());
		drawable.draw(canvas);
		return bitmap;
	}

	private static Drawable getIcon(PackageManager pManager, AppInfo app, String packageName)
	{
		if (app.appInfoExtra.size() > 1) {
			return mContext.getDrawable(R.drawable.ic_apps);
		}
		AppInfo old = appListFW.get(app.UID2);
		if ( (old != null) && (old.icon != null) && old.appInfoExtra.keySet().equals(app.appInfoExtra.keySet()) ) {
			return old.icon; // loading one is slow
		}
		try {
			return pManager.getApplicationIcon(packageName);
		} catch (Exception e) {
			Logs.myLog("Cannot get icon: " + packageName, 3);
			return mContext.getDrawable(R.drawable.ic_alert);
		}
	}

	// Android needs one, and with it the user can choose what to see
	private static void createNotificationChannel(String channelId, int channelName) {
		NotificationChannel notificationChannel = new NotificationChannel(channelId, mContext.getString(channelName), NotificationManager.IMPORTANCE_DEFAULT);
		notificationChannel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
		notificationManager.createNotificationChannel(notificationChannel);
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

	static void notifyNewApps(List<String> names) {

		Logs.myLog("Notify New Apps: " + names , 2);

		notificationManager.notify(200, // we overwrite the current notification
				notification(CHANNEL_NEW_APPS, TextUtils.join(", ", names))
						.setContentTitle(mContext.getString(blocksNewApps() ? R.string.new_apps_blocked : R.string.new_apps_found))
						.setStyle(new Notification.BigTextStyle().bigText(TextUtils.join("\n", names))).build());
	}

	// Not every phone has a screen or an app for everything. Say so: a crash would let the blocked apps out
	static void open(Context context, Intent intent)
	{
		try {
			context.startActivity(intent);
		} catch (ActivityNotFoundException e) {
			cannotOpen(context, e);
		}
	}

	static void cannotOpen(Context context, ActivityNotFoundException e)
	{
		Logs.myLog("Cannot open: " + e.getMessage(), 1);
		Toast.makeText(context, R.string.cannot_open, Toast.LENGTH_LONG).show();
	}


	public static void updateMyWidgets() {

		Logs.myLog("Updating widgets", 2);

		// Basically all widgets receive all the broadcasts
		// No matter how many Widgets there are the Widget Class
		// is only called once.

		// This is why you should cycle through Widget IDs in the
		// widget itself - not from here...

		Intent updateIntent = new Intent();
		// Action has to be a ACTION_APPWIDGET_* otherwise Widgets
		// will not receive
		updateIntent.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
		sendInternal(updateIntent);

	}

}
