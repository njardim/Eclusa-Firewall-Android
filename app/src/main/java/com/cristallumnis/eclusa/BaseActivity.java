package com.cristallumnis.eclusa;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.window.OnBackInvokedDispatcher;

import java.text.Normalizer;
import java.util.Locale;

/** What newer versions of Android expect from every screen, and the search that each has. */
abstract class BaseActivity extends Activity {

    private View searchBar;
    private EditText searchField;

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

    // Every screen has a list to search, and an icon that shows and hides the field for that
    void setUpSearch(int iconId) {
        searchBar = findViewById(R.id.search_bar);
        searchField = findViewById(R.id.search_text);
        View clear = findViewById(R.id.search_clear);
        clear.setOnClickListener(v -> searchField.setText(""));
        searchField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                clear.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
                search(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        findViewById(iconId).setOnClickListener(v -> {
            if (!closeSearch()) {
                searchBar.setVisibility(View.VISIBLE);
                searchField.setFocusableInTouchMode(true);
                searchField.requestFocus();
                // Of this field: Android 17 ignores toggleSoftInput()
                keyboard().showSoftInput(searchField, 0);
            }
        });
    }

    abstract void search(String text);

    // What the user types and what we look in, both without accents and capitals: "camara" finds
    // "Câmara". In the same way for every language, or "internet" does not find "Internet" in Turkish.
    static String simplify(String text) {
        StringBuilder simple = new StringBuilder(text.length());
        for (char c : Normalizer.normalize(text, Normalizer.Form.NFD).toCharArray()) {
            if ((c < 0x300) || (c > 0x36F)) { // the accents, which are apart now
                simple.append(c == 'ı' ? 'i' : c);
            }
        }
        return simple.toString().toLowerCase(Locale.ROOT);
    }

    // Returns false if it was not open
    boolean closeSearch() {
        if (searchBar.getVisibility() != View.VISIBLE) {
            return false;
        }
        keyboard().hideSoftInputFromWindow(searchField.getWindowToken(), 0);
        searchBar.setVisibility(View.GONE);
        searchField.setText("");
        return true;
    }

    private InputMethodManager keyboard() {
        return getSystemService(InputMethodManager.class);
    }

    @SuppressLint("GestureBackNavigation") // see onCreate()
    @Override
    public void onBackPressed() {
        if (!closeSearch()) {
            super.onBackPressed();
        }
    }
}
