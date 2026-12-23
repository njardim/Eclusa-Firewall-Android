package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.junit.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

/** App names end up in the log, and any app can pick its own name. */
public class LogsTest extends FirewallTestCase {

    private String shown(String line, int id) {
        LogAdapter adapter = new LogAdapter(app, new ArrayList<>(Collections.singletonList(line)));
        View row = adapter.getView(0, null, new FrameLayout(app));
        return ((TextView) row.findViewById(id)).getText().toString();
    }

    @Test
    public void appNameCannotAddLogLines() {
        Logs.clearLog();
        int before = Logs.getLogBufferList().size();

        Logs.myLog("Block App: Game\n1\r\nx\u2028y", 1);

        assertEquals(before + 1, Logs.getLogBufferList().size());
        assertTrue(Logs.getLogBufferList().get(before).endsWith("Block App: Game 1  x y"));
    }

    // The firewall can run for months without anybody opening the app
    @Test
    public void logDoesNotGrowForeverInTheBackground() {
        Logs.clearLog();
        File log = new File(Global.storage().getFilesDir(), Logs.FILE_LOG);
        char[] line = new char[1_000_000];
        Arrays.fill(line, 'x');
        for (int i = 0; i < 6; i++) {
            Logs.myLog(new String(line), 1);
        }

        assertTrue(log.length() > 6_000_000);

        Global.getAppList();

        assertTrue(log.length() < 1_000_000);
        Logs.clearLog();
    }

    @Test
    public void shortLinesDoNotCrashTheLogScreen() {
        assertEquals("1", shown("1", R.id.activity_logs_row_text));
        assertEquals("1234567890123456", shown("1234567890123456", R.id.activity_logs_row_text));
    }

    @Test
    public void logcatLinesKeepTheirDate() {
        String line = "12-22 05:11:41.936 E/AndroidRuntime( 2920): FATAL";
        assertEquals("12-22 05:11:41", shown(line, R.id.activity_logs_row_date));
        assertEquals("E/AndroidRuntime( 2920): FATAL", shown(line, R.id.activity_logs_row_text));
    }
}
