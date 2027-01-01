package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ListView;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.fakes.RoboMenuItem;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowPopupMenu;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

/** The user decides if there is a log. And app names end up in it, although any app can pick its own name. */
public class LogsTest extends FirewallTestCase {

    private File log;

    @Before
    public void useLogs() {
        log = new File(Global.storage().getFilesDir(), Logs.FILE_LOG);
        Logs.setLevel(1);
        Logs.clear();
    }

    @After
    public void noLogs() {
        Logs.setLevel(0);
        Logs.clear();
    }

    private String shown(String line, int id) {
        LogAdapter adapter = new LogAdapter(app);
        adapter.add(line);
        View row = adapter.getView(0, null, new FrameLayout(app));
        return ((TextView) row.findViewById(id)).getText().toString();
    }

    @Test
    public void nothingIsLoggedUntilTheUserWantsIt() {
        noLogs();
        prefs.edit().remove("settingsLogLevel").commit();
        startApp();

        installBlocked("evil.app", 10123);
        send(service(), Global.FIREWALL_START);

        assertFalse(log.exists());
        assertEquals(View.VISIBLE, screen(ActivityLogs.class).findViewById(R.id.activity_logs_off).getVisibility());
    }

    @Test
    public void userChoosesTheLevel() {
        ActivityLogs screen = (ActivityLogs) screen(ActivityLogs.class);
        int[] items = {R.id.action_log_0, R.id.action_log_1, R.id.action_log_2, R.id.action_log_3, R.id.action_log_4};
        for (int level = 4; level >= 0; level--) {
            screen.findViewById(R.id.activity_logs_menu_icon).performClick();
            ShadowPopupMenu menu = Shadow.extract(ShadowPopupMenu.getLatestPopupMenu());
            menu.getOnMenuItemClickListener().onMenuItemClick(new RoboMenuItem(items[level]));

            Global.getSettings(); // as in the next process
            assertEquals(level, Global.settingsLogLevel);
            assertEquals(level == 0 ? View.VISIBLE : View.GONE, screen.findViewById(R.id.activity_logs_off).getVisibility());
        }
    }

    /** The item says what to do. On top of the levels that would not fit in the menu. */
    @Test
    public void levelsHaveAShortTitle() {
        screen(ActivityLogs.class).findViewById(R.id.activity_logs_menu_icon).performClick();
        MenuItem levels = ShadowPopupMenu.getLatestPopupMenu().getMenu().findItem(R.id.action_logging_level);

        assertEquals("Select Logging Level", levels.getTitle());
        assertEquals("Logging Level", ReflectionHelpers.callInstanceMethod(levels.getSubMenu(), "getHeaderTitle"));
    }

    @Test
    public void screenFindsLinesOfTheLog() {
        Logs.myLog("Block App: Alpha", 1);
        Logs.myLog("Block App: Beta", 1);
        Activity screen = screen(ActivityLogs.class);
        ListView list = screen.findViewById(R.id.activity_logs_listview);
        assertTrue(list.getCount() >= 2);

        ((EditText) screen.findViewById(R.id.search_text)).setText("alpha");

        assertEquals(1, list.getCount());
    }

    @Test
    public void screenDoesNotWaitWhileTheLogIsShared() {
        ShadowApplication started = Shadow.extract(app);

        Logs.share();
        Logs.share(); // two quick taps
        assertNull(started.getNextStartedActivity());
        waitForThread("ShareLog");
        ShadowLooper.idleMainLooper();

        assertNotNull(started.getNextStartedActivity());
        assertNull(started.getNextStartedActivity());
    }

    @Test
    public void appNameCannotAddLogLines() {
        int before = Logs.read().size();

        Logs.myLog("Block App: Game\n1\r\nx\u2028y", 1);

        assertEquals(before + 1, Logs.read().size());
        assertTrue(Logs.read().get(before).endsWith("Block App: Game 1  x y"));
    }

    // The firewall can run for months without anybody opening the app
    @Test
    public void logDoesNotGrowForeverInTheBackground() {
        char[] line = new char[1000];
        Arrays.fill(line, 'x');
        for (int i = 0; i < 6000; i++) {
            Logs.myLog("Line " + i + ": " + new String(line), 1);
        }
        assertTrue(log.length() > 6_000_000);

        Global.getAppList();

        // The user may have turned it on to see what happened just now
        List<String> left = Logs.read();
        assertTrue(log.length() < 2_600_000);
        assertTrue("" + left.size(), left.size() > 2000);
        int first = 6000 - left.size();
        assertTrue(left.get(0).contains(Logs.SEPARATOR + "Line " + first + ": x"));
        assertTrue(left.get(left.size() - 1).contains(Logs.SEPARATOR + "Line 5999: x"));

        Logs.myLog("Still works", 1);
        assertEquals(left.size() + 1, Logs.read().size());
    }

    @Test
    public void logWithOneHugeLineIsCleared() throws Exception {
        Files.write(log.toPath(), new byte[5_000_001]);

        Logs.checkLogSize();

        assertEquals(0, log.length());
    }

    @Test
    public void everyLineIsShown() {
        String line = "12:30:00 Thu 24/12/2026" + Logs.SEPARATOR + "Firewall" + Logs.SEPARATOR + "on";
        assertEquals("12:30:00 Thu 24/12/2026", shown(line, R.id.activity_logs_row_date));
        assertEquals("Firewall" + Logs.SEPARATOR + "on", shown(line, R.id.activity_logs_row_text));
        assertEquals("1", shown("1", R.id.activity_logs_row_text)); // not from us
        assertEquals("", shown("1", R.id.activity_logs_row_date));
    }
}
