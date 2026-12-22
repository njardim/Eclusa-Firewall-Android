package net.stargw.karma;

import android.app.Activity;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.window.OnBackInvokedDispatcher;

/**
 * What newer versions of Android expect from every screen.
 */
abstract class BaseActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Android 16 does not call onBackPressed() by itself any more
        if (Build.VERSION.SDK_INT >= 36) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::onBackPressed);
        }
    }

    @Override
    public void setContentView(int layout) {
        super.setContentView(layout);

        // Android 15 draws us below its bars and the keyboard. Older versions make room by themselves
        if (Build.VERSION.SDK_INT >= 35) {
            findViewById(android.R.id.content).setOnApplyWindowInsetsListener((view, insets) -> {
                Insets used = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(used.left, used.top, used.right, used.bottom);
                return WindowInsets.CONSUMED;
            });
        }
    }

    // Ask for the keyboard of this field: Android 17 ignores toggleSoftInput()
    void showKeyboard(EditText field) {
        field.setFocusableInTouchMode(true);
        field.requestFocus();
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(field, 0);
    }
}
