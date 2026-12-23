// Changed from the original version: see README.md
package com.cristallumnis.eclusa;

import androidx.core.content.ContextCompat;
import androidx.core.app.PendingIntentCompat;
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
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.preference.PreferenceManager;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.View.OnClickListener;
import android.widget.Button;
import android.widget.TextView;

import androidx.core.app.NotificationCompat;

public class Global extends Application {

	
	private static Context mContext;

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
	static boolean rebuildGUIappList = true;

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
	static Boolean settingsEnableBoot = false;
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

		notificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);

		createNotificationChannel(CHANNEL_START_STOP, "Non-interactive Start/Stop Alert");
		createNotificationChannel(CHANNEL_NEW_APPS, "New App Alert");
		createNotificationChannel(CHANNEL_ABORT, "FW Abort Alert");

		Global.getSettings();

		Logs.getLoggingLevel(); // gets level + housekeeping

		Logs.myLog("Global - onCreate()", 2);

		Rules.checkInstallation();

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

		Logs.myLog("Global -> onCreate() -> Global.getAppListBackground()", 2);
		Global.getAppListBackground();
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
		// SharedPreferences p = PreferenceManager.getDefaultSharedPreferences(Global.getContext());
		// settingsFirewallStateOn = p.getBoolean("settingsFirewallStateOn", false);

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
		ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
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
		return PreferenceManager.getDefaultSharedPreferences(mContext).getBoolean("settingsFirewallWanted", false);
	}

	public static void setFirewallWanted(boolean wanted)
	{
		PreferenceManager.getDefaultSharedPreferences(mContext).edit().putBoolean("settingsFirewallWanted", wanted).apply();
	}

	//
	// Display a popup info screen
	//
	public static void infoMessage(final Context context, String header, String message)
	{
		final Dialog info = new Dialog(context);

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
		SharedPreferences p = PreferenceManager.getDefaultSharedPreferences(Global.getContext());

		settingsEnableBoot = p.getBoolean("settingsEnableBoot", false);
		// settingsDetailedLogs = p.getBoolean("settingsDetailedLogs", false);
		settingsLoggingLevel = p.getInt("settingsLoggingLevel", 1);
		settingsSortOption = p.getInt("settingsSortOption", 0);
		settingsSubnet = p.getString("settingsSubnet", "");
		settingsEnableLogcat = p.getBoolean("settingsEnableLogcat", false);

	}

	public static void saveSetings()
	{
		SharedPreferences p = PreferenceManager.getDefaultSharedPreferences(Global.getContext());

		p.edit().putInt("settingsLoggingLevel", settingsLoggingLevel).commit();
		p.edit().putBoolean("settingsEnableBoot", settingsEnableBoot).apply();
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

		final Dialog info = new Dialog(context);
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
		return PreferenceManager.getDefaultSharedPreferences(mContext).getInt("settingsAutoFW", 1) == 1;
	}

	// The rule of an app. If it is new it gets one: 25 = notify, 45 = notify and block
	private static synchronized int getRule(int uid)
	{
		int fw = Rules.share(uid);
		if (fw == Rules.NONE) {
			SharedPreferences p = PreferenceManager.getDefaultSharedPreferences(Global.getContext());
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

		// better than iterator?
		// for(int i = 0, l = appListFW.size(); i < l; i++)

		Iterator<Integer> it = Global.appListFW.keySet().iterator();

		while (it.hasNext())
		{
			int key = it.next();
			AppInfo app = Global.appListFW.get(key);
			app.flush = true;
			app.enabled = false; // reset
			// app.expandView = false;
			// app.appInfoExtra = null; // these may have changed...
		}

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

			getAppDetail(packageInfo);

			// Logs.myLog(id + "added: " + app.name + " " + appList.size(), 1);

			// Logs.myLog("-------------------", 3);
		}

		Logs.myLog("getAppList() = " +  Global.appListFW.size() + " (user + system)", 2);

		// Tidy up deleted apps

		it = Global.appListFW.keySet().iterator();
		while (it.hasNext()) {
			int uid = it.next();
			AppInfo app = Global.appListFW.get(uid);
			if (app.flush == true)
			{
				Logs.myLog("App Removed via Flush: " + uid + " " + app.name, 2);
				Global.appListFW.remove(uid);
				rebuildGUIappList = true;
			}
		}

		Set<String> installed = new HashSet<>();
		for (PackageInfo info : packageInfoList) {
			installed.add(info.packageName);
		}
		Rules.forgetAllowed(installed);

		SharedPreferences p = PreferenceManager.getDefaultSharedPreferences(Global.getContext());

		// Notify new apps
		String newAppText = "";

		it = Global.appListFW.keySet().iterator();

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
				newAppText = newAppText + thisApp.name + "\n";
				// Change so does not notify again, but still new
				thisApp.fw = 20;
				Rules.set(thisApp.UID2, 20);
			}
			if (thisApp.fw == 45)
			{
				rebuildGUIappList = true;
				Logs.myLog("Notify App: " +  thisApp.name, 3);
				newAppText = newAppText + thisApp.name + "\n";
				// Change so does not notify again, but still new
				thisApp.fw = 40;
				Rules.set(thisApp.UID2, 40);
			}
		}


		if (!newAppText.isEmpty()) {
			notifyNewApp(newAppText);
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

	public static void getAppDetail(PackageInfo packageInfo) {

		Logs.myLog("========= getAppDetail()", 3 );

		AppInfo app = new AppInfo();

		ApplicationInfo applicationInfo = packageInfo.applicationInfo;

		PackageManager pManager = mContext.getPackageManager();

		String packageName = packageInfo.packageName;


		Logs.myLog("Package: " + packageName + " UID = " + applicationInfo.uid, 3 );


		app.internet = false;
		try {
			packageInfo = Global.getContext().getPackageManager().getPackageInfo(packageName, PackageManager.GET_PERMISSIONS);

			app.internet = usesInternet(packageInfo);

		} catch (PackageManager.NameNotFoundException e) {
			if (Global.settingsLoggingLevel > 2) {
				e.printStackTrace();
			}
		} catch (Exception e) {
			if (Global.settingsLoggingLevel > 2) {
				e.printStackTrace();
			}
		}

		if (app.internet == false)
		{
			// We are not interested in package
			Logs.myLog("No Internet - Ignore!", 3 );
			return;
		}

		app.name = pManager.getApplicationLabel(applicationInfo).toString();
		if (app.name == null)
		{
			app.name = packageName;
		}

		app.enabled = applicationInfo.enabled;

		app.UID2 = applicationInfo.uid; // change to a string??

		// String[] parts = applicationInfo.processName.split(":");
		// app.processName = parts[0];

		app.system = false;
		// Is it a system apps
		if (!((applicationInfo.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) == 0)) {
			app.system = true;
		}

		try {
			// override system app if the app has a launcher
			if (pManager.getLaunchIntentForPackage(packageInfo.packageName) != null)
			{
				app.system = false;
			}
		} catch (Exception e) {
			if (Global.settingsLoggingLevel > 2) {
				e.printStackTrace();
			}
		}

		// override system app if the app has a UID of 1000 or smaller
		if (app.UID2 <= 1000)
		{
			app.system = true;
		}


		// if ( (app.internet == true) && (app.enabled == true) )
		if (app.internet == true) // we care about disabled apps now
		{
			AppInfo appFW;

			AppInfoExtra appInfoExtra = new AppInfoExtra();
			appInfoExtra.packageEnabled = app.enabled;
			appInfoExtra.packageFQDN = packageName;
			appInfoExtra.packageName = app.name;


			if (appListFW.containsKey(app.UID2)) {
				appFW = appListFW.get(app.UID2);
				Logs.myLog("Existing UID " + app.UID2 + " " + packageName, 4 );
				appFW.enabled = appFW.enabled | app.enabled;
				appFW.system = appFW.system | app.system;
			} else {
				Logs.myLog("New UID " + app.UID2 + " " + packageName, 4 );
				appFW = new AppInfo();
				appFW.name = app.name;
				appFW.UID2 = app.UID2;
				appFW.enabled = app.enabled;
				appFW.system = app.system;
				appFW.appInfoExtra = new HashMap<String, AppInfoExtra>();
				appListFW.put(app.UID2,appFW); // replacing?
			}

			if (!(appFW.appInfoExtra.containsKey(appInfoExtra.packageFQDN)))
			{
				appFW.appInfoExtra.put(appInfoExtra.packageFQDN,appInfoExtra);
			}

			if (packageName.equals(AppInfo.PUSH_SERVICE) && ((applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0)) {
				appFW.push = true; // the real one: anybody can use the name on a phone without it
				appFW.name = app.name;
			} else if ( (appFW.appInfoExtra.size() > 1) && !appFW.push ) {
				appFW.name = "_Apps (UID " + app.UID2 + ")";
			}

			appFW.internet = true;

			getIcon(pManager,appFW); // assigns it to app

/*
			Logs.myLog("App Name:      " + app.name, 3);
			Logs.myLog("Package Name:  " + packageName, 3);
			// Logs.myLog("Process Name:  " + app.processName, 3);
			Logs.myLog("App UID2:      " + app.UID2, 3);
			Logs.myLog("System:        " + app.system, 3);
			Logs.myLog("Enabled:        " + app.enabled, 3);
*/
			appFW.flush = false;

		}


		return;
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

	public static void getIcon (PackageManager pManager, AppInfo apps)
	{

		// Logs.myLog("App get icon: " + apps.name, 1);
		if ( (apps.icon == null) && (apps.appInfoExtra.size() > 2) )
		{
			// More than two packages share same UID so we have
			// already assigned the system icon.
			return;
		}

		if (apps.appInfoExtra.size() > 1) {
			apps.icon = getContext().getResources().getDrawable(R.drawable.ic_apps);
		} else {
			if (apps.icon == null) {
				try {
					apps.icon = pManager.getApplicationIcon(apps.appInfoExtra.get(apps.appInfoExtra.keySet().toArray()[0]).packageFQDN);
				} catch (Exception e) {
					apps.icon = getContext().getResources().getDrawable(R.drawable.ic_alert);
					Logs.myLog("Cannot get icon: " + apps.appInfoExtra.get(apps.appInfoExtra.keySet().toArray()[0]).packageFQDN, 3);
				}
			}
		}

	}

	// Android 8 and up need one, and with it the user can choose what to see
	private static void createNotificationChannel(String channelId, String channelName) {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
			NotificationChannel notificationChannel = new NotificationChannel(channelId, channelName, NotificationManager.IMPORTANCE_DEFAULT);
			notificationChannel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
			notificationManager.createNotificationChannel(notificationChannel);
		}
	}

	// What our notifications do when the user taps on them
	static PendingIntent openGUI() {
		return PendingIntentCompat.getActivity(mContext, 0,
				new Intent(mContext, ActivityMain.class), PendingIntent.FLAG_UPDATE_CURRENT, false);
	}

	static NotificationCompat.Builder notification(String channelId, String text) {
		return new NotificationCompat.Builder(mContext, channelId)
				.setContentTitle(mContext.getString(R.string.app_name))
				.setContentText(text)
				.setSmallIcon(R.drawable.ic_shield)
				.setColor(ContextCompat.getColor(mContext, R.color.brand))
				.setAutoCancel(true)
				.setContentIntent(openGUI());
	}

	static void notifyNewApp(String myText) {

		Logs.myLog("Notify New App: " + myText , 2);

		notificationManager.notify(200, // we overwrite the current notification
				notification(CHANNEL_NEW_APPS, blocksNewApps() ? "New Apps Blocked!" : "New Apps Found!")
						.setStyle(new NotificationCompat.BigTextStyle().bigText(myText)).build());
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
