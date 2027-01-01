package com.cristallumnis.eclusa;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.util.SizeF;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.RemoteViews;

import org.junit.Test;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

import java.io.FileOutputStream;
import java.io.IOException;

/** Not a test: the app draws its own screens and widgets for our pictures. See make.sh */
@Config(sdk = 36, qualifiers = "en-w360dp-h720dp-xxhdpi", shadows = GuiTest.ShadowWallpaper.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PicturesTest extends FirewallTestCase {
    private static final String DIR = "build/pictures/";

    @Test
    public void screens() throws Exception {
        add("browser", 10301, "Browser", Rules.ALLOWED);
        add("calculator", 10302, "Calculator", Rules.BLOCKED);
        add("camera", 10303, "Camera", Rules.BLOCKED);
        add("chat", 10304, "Chat", Rules.ALLOWED);
        add("mail", 10305, "Mail", Rules.ALLOWED);
        add("maps", 10306, "Maps", Rules.ALLOWED);
        add("music", 10307, "Music", Rules.ALLOWED);
        add("notes", 10308, "Notes", Rules.BLOCKED);
        add("photos", 10309, "Photos", Rules.BLOCKED);
        add("puzzle", 10310, "Puzzle Game", Rules.ALLOWED);
        add("racing", 10311, "Racing Game", Rules.BLOCKED);
        add("torch", 10312, "Torch", Rules.BLOCKED);
        add("weather", 10313, "Weather", Rules.ALLOWED);
        prefs.edit().putBoolean("settingsAlwaysOnAsked", true).commit();
        Global.getAppList();
        Global.setFirewallState(true);

        Activity main = screen(ActivityMain.class);
        draw("main-on", main);
        Global.setFirewallState(false);
        draw("main-off", main);
        main.findViewById(R.id.activity_main_firewall_icon).performClick();
        drawDialog("enable");
        Global.setFirewallState(true);
        main.findViewById(R.id.activity_main_filter_icon).performClick();
        ((EditText) main.findViewById(R.id.search_text)).setText("game");
        draw("search", main);
        main.finish();

        Rules.set(10311, Rules.NEW_BLOCKED);
        Rules.set(10312, Rules.NEW_BLOCKED);
        Global.getAppList();
        screen(ActivityMain.class);
        drawDialog("new-apps");
    }

    @Test
    public void widgets() throws Exception {
        Global.setFirewallState(true);
        add("mail", 10401, "Mail", Rules.ALLOWED);
        add("puzzle", 10402, "Puzzle Game", Rules.ALLOWED);
        add("direct", 10403, "Apps Direct", Rules.BLOCKED);
        for (int uid = 10401; uid <= 10403; uid++) Rules.setWidget(uid, uid);
        draw("widget-mail-on", new Widget2Provider(), 10401);
        draw("widget-puzzle-on", new Widget2Provider(), 10402);
        draw("widget-direct-off", new Widget2Provider(), 10403);
        // Last: the edge of the shields comes out a little different if this one is drawn before the others
        draw("widget-w1-on", new Widget1Provider(), 1);
    }

    private void add(String icon, int uid, String name, int rule) {
        install("org.example." + icon, uid, name);
        packages().setApplicationIcon("org.example." + icon,
                new BitmapDrawable(app.getResources(), BitmapFactory.decodeFile(DIR + icon + ".png")));
        Rules.set(uid, rule);
    }

    private void draw(String file, Activity screen) throws IOException {
        ShadowLooper.idleMainLooper();
        draw(file, screen.getWindow().getDecorView());
    }

    private void drawDialog(String file) throws IOException {
        ShadowLooper.idleMainLooper();
        draw(file, ShadowDialog.getLatestDialog().getWindow().getDecorView());
        ShadowDialog.getLatestDialog().dismiss();
    }

    /** As the home screen draws it, in a cell of 80 x 104 dp */
    private void draw(String file, StateWidget widget, int id) throws IOException {
        RemoteViews size = ReflectionHelpers.callInstanceMethod(widget.draw(app, id), "getRemoteViewsToApply",
                ClassParameter.from(Context.class, app), ClassParameter.from(SizeF.class, new SizeF(80, 104)));
        View view = size.apply(app, null);
        float density = app.getResources().getDisplayMetrics().density;
        view.measure(View.MeasureSpec.makeMeasureSpec(Math.round(80 * density), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(Math.round(104 * density), View.MeasureSpec.EXACTLY));
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());

        // Icons are round on the phones in our pictures. An icon only takes the mask when its size changes
        Path circle = new Path();
        circle.addCircle(50, 50, 50, Path.Direction.CW);
        ReflectionHelpers.setStaticField(AdaptiveIconDrawable.class, "sMask", circle);
        for (int part : new int[]{R.id.widget_icon, R.id.widget_shield}) {
            Drawable icon = ((ImageView) view.findViewById(part)).getDrawable();
            if (icon instanceof LayerDrawable) icon = ((LayerDrawable) icon).getDrawable(0);
            if (icon instanceof AdaptiveIconDrawable) {
                Rect bounds = icon.copyBounds();
                icon.setBounds(0, 0, 1, 1);
                icon.setBounds(bounds);
            }
        }
        draw(file, view);
    }

    private void draw(String file, View view) throws IOException {
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        try (FileOutputStream out = new FileOutputStream(DIR + file + ".png")) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
