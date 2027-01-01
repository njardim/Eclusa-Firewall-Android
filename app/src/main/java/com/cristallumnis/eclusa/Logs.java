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
    private static boolean sharing = false; // only for the main thread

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
        String line = oneLine(DATE.format(LocalDateTime.now()) + SEPARATOR + text) + "\n";
        try {
            if (logFile == null) {
                logFile = new FileOutputStream(file(), true);
            }
            logFile.write(line.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.w(TAG, "Cannot write to the log: " + e);
        }
    }

    static String oneLine(String text) {
        return CONTROL_CHARS.matcher(text).replaceAll(" ");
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

    // Keeps the newest half, from the start of a line
    static synchronized void checkLogSize() {
        if (file().length() <= MAX_SIZE) {
            return;
        }
        close();
        try {
            byte[] log = Files.readAllBytes(file().toPath());
            int start = log.length - MAX_SIZE / 2;
            while ((start < log.length) && (log[start - 1] != '\n')) {
                start++;
            }
            Files.write(file().toPath(), Arrays.copyOfRange(log, start, log.length));
        } catch (IOException e) {
            Log.w(TAG, "Cannot shorten the log: " + e);
        }
    }

    static synchronized void clear() {
        close();
        file().delete();
        sharedFile().delete();
        myLog(Global.getContext().getString(R.string.cleared), 1);
    }

    private static void close() {
        if (logFile != null) {
            try {
                logFile.close();
            } catch (IOException e) {
                Log.w(TAG, "Cannot close the log: " + e);
            }
            logFile = null;
        }
    }

    private static File file() {
        return new File(Global.storage().getFilesDir(), FILE_LOG);
    }

    // The folder has to be in file_paths.xml
    private static File sharedFile() {
        return new File(Global.getContext().getCacheDir(), "temp/Eclusa-logcat.txt");
    }

    // On another thread: it can take a while, and the screen and the firewall must not wait for it
    static void share() {
        if (sharing) {
            return; // two quick taps
        }
        sharing = true;
        new Thread(() -> {
            writeSharedFile();
            Global.getContext().getMainExecutor().execute(() -> {
                sharing = false;
                openSharedFile();
            });
        }, "ShareLog").start();
    }

    // Our log, and what Android has about us in its own
    private static void writeSharedFile() {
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
    }

    // Other apps can only read this one, and only if the user shares it with them
    private static void openSharedFile() {
        Context context = Global.getContext();
        Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", sharedFile());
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
