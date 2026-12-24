// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** What the firewall did. Only if the user wants to know: there is no log until then. */
final class Logs {

    static final String FILE_LOG = "Eclusa-log.txt"; // not in a backup, see data_extraction_rules.xml
    static final String SEPARATOR = " @@ "; // between the date and the message

    private static final String TAG = "Eclusa";
    private static final int MAX_SIZE = 5_000_000; // bytes
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("HH:mm:ss EEE dd/MM/yyyy", Locale.ENGLISH);
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}\\u0085\\u2028\\u2029]");

    private static OutputStream logFile = null;

    private Logs() {
    }

    // From 1, what the firewall does, to 4, every detail. With 0 it does nothing
    static synchronized void myLog(String text, int level) {
        if (level > Global.settingsLogLevel) {
            return;
        }
        if (Global.settingsEnableLogcat) {
            Log.w(TAG, text);
        }
        // Any app can choose its own name: do not let it add lines to the log
        String line = CONTROL_CHARS.matcher(DATE.format(LocalDateTime.now()) + SEPARATOR + text).replaceAll(" ") + "\n";
        try {
            if (logFile == null) {
                logFile = new FileOutputStream(file(), true);
            }
            logFile.write(line.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.w(TAG, "Cannot write to the log: " + e);
        }
    }

    // Only stored if the user chooses it. Turning the logs off keeps what is there
    static void setLevel(int level) {
        Global.settingsLogLevel = level;
        Global.prefs().edit().putInt("settingsLogLevel", level).apply();
    }

    static void setLogcat(boolean enable) {
        Global.settingsEnableLogcat = enable;
        Global.prefs().edit().putBoolean("settingsEnableLogcat", enable).apply();
    }

    // Until version 1.3 they were on, although nobody had asked for them
    static void forgetUnwanted() {
        if (!Global.prefs().contains("settingsLogLevel")) {
            deleteFiles();
            new File(Global.getContext().getFilesDir(), FILE_LOG).delete(); // version 1.1 used another storage
        }
    }

    static List<String> read() {
        if (file().length() > 0) {
            try {
                return Arrays.asList(new String(Files.readAllBytes(file().toPath()), StandardCharsets.UTF_8).split("\n"));
            } catch (IOException e) {
                Log.w(TAG, "Cannot read the log: " + e);
            }
        }
        return Collections.emptyList();
    }

    static void checkLogSize() {
        if (file().length() > MAX_SIZE) {
            clear();
        }
    }

    static void clear() {
        deleteFiles();
        myLog(Global.getContext().getString(R.string.cleared), 1);
    }

    private static synchronized void deleteFiles() {
        if (logFile != null) {
            try {
                logFile.close();
            } catch (IOException e) {
                Log.w(TAG, "Cannot close the log: " + e);
            }
            logFile = null;
        }
        file().delete();
        sharedFile().delete();
    }

    private static File file() {
        return new File(Global.storage().getFilesDir(), FILE_LOG);
    }

    // The folder has to be in file_paths.xml
    private static File sharedFile() {
        return new File(Global.getContext().getCacheDir(), "temp/Eclusa-logcat.txt");
    }

    // Our log, and what Android has about us in its own
    static void share() {
        Context context = Global.getContext();
        File shared = sharedFile();
        shared.getParentFile().mkdirs();
        try (OutputStream out = new FileOutputStream(shared)) {
            if (file().exists()) {
                Files.copy(file().toPath(), out);
            }
            out.write("\n\n======= ANDROID LOGCAT =======\n\n".getBytes(StandardCharsets.UTF_8));
            copyLogcat(out);
        } catch (IOException e) {
            Log.w(TAG, "Cannot share the log: " + e);
        }

        // Other apps can only read this one, and only if the user shares it with them
        Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", shared);
        Global.open(context, new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private static void copyLogcat(OutputStream out) throws IOException {
        try (InputStream in = new ProcessBuilder("logcat", "-v", "time", "-d").redirectErrorStream(true)
                .start().getInputStream()) {
            in.transferTo(out);
        } catch (IOException e) {
            out.write(("Cannot read logcat: " + e).getBytes(StandardCharsets.UTF_8));
        }
    }
}
