package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.junit.Test;

import java.util.ArrayList;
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
