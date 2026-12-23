// Changed from the original version: see README.md
package com.cristallumnis.eclusa;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.regex.Pattern;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.format.Time;
import android.util.Log;

import androidx.core.content.FileProvider;

public class Logs {

	static final String FILE_LOG = "Eclusa-log.txt";
	static final String FILE_LOGCAT = "Eclusa-logcat.txt";
	
	static final String SEPARATOR = " @@ "; // between the date and the message

	private static final String TAG = "Eclusa";
	private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}\\u0085\\u2028\\u2029]");
	private static FileOutputStream logFile = null;
	
	public Logs() {
		// TODO Auto-generated constructor stub

	}

	public static ArrayList<String> getLogBufferList()
	{
		ArrayList<String> logBuffer = new ArrayList<String>();
		
		File file = new File(Global.storage().getFilesDir(), FILE_LOG);
		
		try {
			BufferedReader br = new BufferedReader(new FileReader(file));
			String line;
	
			while ((line = br.readLine()) != null) {
				logBuffer.add(line);
			}
			Logs.myLog("Loaded log file: " + file, 2);
			br.close();
		} catch (Exception e) {
			// TODO Auto-generated catch block
			Log.w(TAG, "Error opening log file: " + e);
		}

		// Do not reverse sort
		// Collections.reverse(logBuffer);
		return logBuffer;

	}
	
	public static synchronized int getLoggingLevel()
	{

		Global.getSettings();

		if (logFile == null)
		{
			Time time = new Time(Time.getCurrentTimezone());
			time.setToNow();

			File file = new File(Global.storage().getFilesDir(), FILE_LOG);

			try {
				// file.createNewFile();
				if (file.length() > 100000)
				{
					logFile = new FileOutputStream(file, false);
				} else {
					logFile = new FileOutputStream(file, true);
				}
				// logBuffer = "\n[" + time.format("%A %d %b %Y at %H:%M:%S") + "] App Started.\n";
				// byte[] data = logBuffer.getBytes();
				// logFile.write(data);
			} catch (Exception e) {
				Log.w(TAG, time.format("%H:%M:%S") + ": Error creating log file: " + file.getAbsolutePath() + " : " + e);
				// e.printStackTrace();
			}
		}
		return Global.settingsLoggingLevel;
	}
	


	// The log of a version that stored it elsewhere
	static void move(Context from, Context to)
	{
		File old = new File(from.getFilesDir(), FILE_LOG);
		if (!old.exists()) {
			return;
		}
		File file = new File(to.getFilesDir(), FILE_LOG);
		try {
			if (!file.exists()) {
				copy(old, file);
			}
		} catch (IOException e) {
			Log.w(TAG, "Error moving log file: " + e);
		}
		old.delete();
	}

	public static synchronized void checkLogSize()
	{
		File file = new File(Global.storage().getFilesDir(), FILE_LOG);

		if (file.length() > 5000000)
		{
			clearLog();
			Logs.myLog("Log file too big. Reset.", 1);
		} else {
			Logs.myLog("Log size = " + file.length(), 3);
		}
	}

	public static synchronized void clearLog()
	{
		Time time = new Time(Time.getCurrentTimezone());
		time.setToNow();
		
		File file = new File(Global.storage().getFilesDir(), FILE_LOG);
		
		try {
			logFile.close();
		} catch (Exception e) {
			Log.w(TAG, time.format("%H:%M:%S") + ": Error closing log file: " + e);
		}
		
		try {
			file.createNewFile();
			logFile = new FileOutputStream(file);

			myLog(Global.getContext().getString(R.string.cleared) ,1);
			/*
			String logBuffer = "[" + time.format("%A %d %b %Y at %H:%M:%S") + "] " + Global.getContext().getString(R.string.cleared) + ".\n";
			byte[] data = logBuffer.getBytes(); 
			logFile.write(data);
			*/
		} catch (Exception e) {
			Log.w(TAG, time.format("%H:%M:%S") + ": Error creating log file: " + file.getAbsolutePath()+ " - " + e);
			// e.printStackTrace();
		}
	}

	public static void shareLogcat()
	{
		Time time = new Time(Time.getCurrentTimezone());
		time.setToNow();

		File myDirPath = new File(Global.getContext().getCacheDir(), "temp");
		myDirPath.mkdirs();

		File file = new File(myDirPath, FILE_LOGCAT);

		File log = new File(Global.storage().getFilesDir(),FILE_LOG);


		try {
			copy(log, file);
		} catch (IOException e) {
			Log.w(TAG, time.format("%H:%M:%S") + ": Error coping log file: " + e );
			// e.printStackTrace();
			Logs.myLog("Cannot share log file: " + e,1);
		}

		myLog("Logcat Path = " + file.toString(),3);

		FileOutputStream fos;
		try {
			fos = new FileOutputStream(file, true); // append
			fos.write("\n\n=======RAW ANDROID LOGCAT BELOW======\n\n".getBytes() );
		} catch (IOException e) {
			// Toast.makeText(Global.getContext(), "Error Exporting to file!", Toast.LENGTH_SHORT).show();
			Logs.myLog("Error appending to logcat: " + e,2);
			Logs.myLog("Cannot share log file: " + e,1);
			return;
		}

		try {
			Process process = Runtime.getRuntime().exec("logcat -v time -d");
			BufferedReader bufferedReader = new BufferedReader(
					new InputStreamReader(process.getInputStream()));

			String line = "";
			while ((line = bufferedReader.readLine()) != null) {
				// write line to file
				line = line + "\n";
				fos.write(line.getBytes() );
			}
			fos.close();
		} catch (Exception e) {
			Logs.myLog("Error running exec to get logcat: " + e,2);
			try {
				fos.write(("Error running exec to get logcat: " + e).getBytes());
			} catch (Exception e2) {

			}
			// return;
			// continue
		}

		// This provides a read only content:// for other apps
		Uri uri2 = FileProvider.getUriForFile(Global.getContext(),Global.getContext().getPackageName() + ".fileprovider",file);

		Intent intent2 = new Intent(Intent.ACTION_SEND);
		intent2.putExtra(Intent.EXTRA_STREAM, uri2);
		intent2.setType("text/plain"); // default!
		intent2.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
		intent2.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
		Global.open(Global.getContext(), intent2);

	}

	static final int CHUNK = (1024*50);

	public static void copy(File src, File dst) throws IOException {
		try (InputStream in = new FileInputStream(src)) {
			try (OutputStream out = new FileOutputStream(dst)) {
				// Transfer bytes from in to out
				byte[] buf = new byte[CHUNK];
				int len;
				while ((len = in.read(buf)) > 0) {
					out.write(buf, 0, len);
				}
			}
		}
	}

	//
	// Logs are very important!
	//
	public static synchronized void myLog(String buf,int level)
	{
		// Log.w(TAG, "LOG = " + level + " : " + Global.settingsLoggingLevel);


		if (level <= Global.settingsLoggingLevel)
		{
			// Log.w(TAG, "LOG = " + level + " : " + Global.settingsLoggingLevel + " " + buf);

			Calendar today = new GregorianCalendar();
			SimpleDateFormat format = new SimpleDateFormat("HH:mm:ss EEE dd/MM/yyyy");
			String humanDate = format.format(today.getTime());

			if (logFile != null)
			{
				// Any app can choose its own name: do not let it add lines to the log
				String logBuffer = CONTROL_CHARS.matcher(humanDate + SEPARATOR + buf).replaceAll(" ") + "\n";

				// Log.w(TAG, time.format("%H:%M:%S") + buf);
				byte[] data = logBuffer.getBytes(); 
				try {
					logFile.write(data);
					if (Global.settingsEnableLogcat == true) {
						Log.w(TAG, buf);
					}
				} catch (Exception e) {
					Log.w(TAG, humanDate + ": Error writing to log file.");
				}
			} else {
				Log.w(TAG, humanDate + ": Error writing to log file.");
			}
		}

	}


}
