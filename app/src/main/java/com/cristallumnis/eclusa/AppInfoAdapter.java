// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.Settings;
import android.text.Annotation;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

/** The apps in a list, each with its rule. */
class AppInfoAdapter extends ArrayAdapter<AppInfo> {

    private final Consumer<AppInfo> tapped;
    private List<AppInfo> all = new ArrayList<>(); // also the ones that do not match the search
    private Map<AppInfo, String> names = new HashMap<>(); // the ones that all was sorted by
    private String search = "";
    private final Set<AppInfo> toggled = new HashSet<>(); // the user showed or hid its packages
    private final Map<String, Bitmap> icons = new HashMap<>(); // loading them is slow. See iconKey()

    AppInfoAdapter(Context context, Consumer<AppInfo> tapped) {
        super(context, 0);
        this.tapped = tapped;
    }

    // The order is one of AppInfo.SORT_...
    void setApps(List<AppInfo> apps, int order) {
        setApps(apps, namesOf(apps), order);
    }

    private void setApps(List<AppInfo> apps, Map<AppInfo, String> names, int order) {
        AppInfo.sort(apps, names, order);
        all = apps;
        this.names = names;
        show();
    }

    private static Map<AppInfo, String> namesOf(List<AppInfo> apps) {
        Map<AppInfo, String> names = new HashMap<>();
        for (AppInfo app : apps) {
            names.put(app, app.name);
        }
        return names;
    }

    // Keeps the order if they are the same apps, with the same names: those depend on the language
    void update(List<AppInfo> apps, int order) {
        Set<String> keys = new HashSet<>();
        for (AppInfo app : apps) {
            keys.add(iconKey(app));
        }
        icons.keySet().retainAll(keys);

        Map<AppInfo, String> newNames = namesOf(apps);
        if (newNames.equals(names)) {
            notifyDataSetChanged();
        } else {
            setApps(apps, newNames, order);
        }
    }

    // An app can only have another icon if it was upgraded
    private static String iconKey(AppInfo app) {
        String packageName = app.iconPackage();
        return (packageName == null) ? "" : packageName + " " + app.updated;
    }

    // By name, or by package
    void search(String text) {
        search = BaseActivity.simplify(text);
        toggled.clear();
        show();
    }

    // What the user finds shows its packages too, or nobody knows why it is there
    private boolean showsPackages(AppInfo app) {
        return toggled.contains(app) == search.isEmpty();
    }

    private void show() {
        setNotifyOnChange(false); // until all are there
        clear();
        for (AppInfo app : all) {
            if (matches(app.name) || !found(app).isEmpty()) {
                add(app);
            }
        }
        notifyDataSetChanged();
    }

    // Also the ones that do not match the search
    int countAll() {
        return all.size();
    }

    // How many of those have a rule that lets them use the Internet
    int countAllowed() {
        int allowed = 0;
        for (AppInfo app : all) {
            if (!Rules.isBlocked(app.fw)) {
                allowed++;
            }
        }
        return allowed;
    }

    private boolean matches(String text) {
        return BaseActivity.simplify(text).contains(search);
    }

    // The packages that the user looks for: a part of the system can have a hundred of them
    private Map<String, AppInfo.Package> found(AppInfo app) {
        Map<String, AppInfo.Package> found = new TreeMap<>(app.packages);
        found.entrySet().removeIf(entry -> !matches(entry.getKey()) && !matches(entry.getValue().name));
        return found;
    }

    @Override
    public View getView(int position, View row, ViewGroup parent) {
        if (row == null) {
            row = LayoutInflater.from(getContext()).inflate(R.layout.activity_apps_row, parent, false);
        }
        AppInfo app = getItem(position);
        boolean blocked = Rules.isBlocked(app.fw);

        TextView name = row.findViewById(R.id.activity_main_row_app_name);
        name.setText(app.name);
        strikeThrough(name, !app.enabled);

        TextView note = row.findViewById(R.id.activity_main_row_app_note);
        note.setVisibility(app.push ? View.VISIBLE : View.GONE);
        if (app.push) {
            note.setText(blocked ? blockedNote() : getContext().getText(R.string.push_service));
        }

        ImageView state = row.findViewById(R.id.activity_main_row_fwstate_icon);
        state.setImageResource(blocked ? R.drawable.state_blocked : R.drawable.state_allowed);
        state.setContentDescription(getContext().getString(blocked ? R.string.state_blocked : R.string.state_allowed));
        state.setOnClickListener(v -> tapped.accept(app));
        row.findViewById(R.id.activity_main_row_app).setOnClickListener(v -> tapped.accept(app));

        ImageView icon = row.findViewById(R.id.activity_main_row_app_icon);
        icon.setImageBitmap(icons.computeIfAbsent(iconKey(app), key -> Global.getIcon(app, Global.ICON_IN_LIST)));
        icon.setOnClickListener(v -> {
            if (!toggled.remove(app)) {
                toggled.add(app);
            }
            notifyDataSetChanged();
        });

        ViewGroup details = row.findViewById(R.id.activity_main_row_app_expand);
        details.removeAllViews();
        if (showsPackages(app)) {
            showDetails(app, details);
        }
        return row;
    }

    // The translations mark the part of the text that has to stand out
    private CharSequence blockedNote() {
        SpannableString note = new SpannableString(getContext().getText(R.string.push_service_blocked));
        for (Annotation mark : note.getSpans(0, note.length(), Annotation.class)) {
            note.setSpan(new ForegroundColorSpan(getContext().getColor(R.color.blocked)),
                    note.getSpanStart(mark), note.getSpanEnd(mark), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return note;
    }

    private void showDetails(AppInfo app, ViewGroup details) {
        Map<String, AppInfo.Package> packages = app.packages; // a scan can replace it
        Map<String, AppInfo.Package> found = found(app);
        if (found.isEmpty()) { // the user looks for the name of the group
            found = packages;
        }
        for (Map.Entry<String, AppInfo.Package> entry : found.entrySet()) {
            String packageName = entry.getKey();
            AppInfo.Package info = entry.getValue();
            if (packages.size() > 1) {
                strikeThrough(addText(details, info.name), !info.enabled);
            }

            TextView text = addText(details, "(" + packageName + ")");
            text.setSingleLine(false); // all of it: the user can look for any part
            text.setTypeface(null, Typeface.ITALIC);
            strikeThrough(text, !info.enabled);
            text.setOnClickListener(v -> Global.open(getContext(), new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + packageName))));
            text.setOnLongClickListener(v -> {
                getContext().getSystemService(ClipboardManager.class).setPrimaryClip(
                        ClipData.newPlainText(getContext().getString(R.string.app_name), packageName));
                return true;
            });
        }
        if (found.size() < packages.size()) { // the rule is for these too
            addText(details, "(+" + (packages.size() - found.size()) + ")");
        }
        addText(details, "UID: " + app.uid);
    }

    private TextView addText(ViewGroup parent, String text) {
        TextView view = new TextView(getContext());
        view.setText(text);
        view.setTextColor(getContext().getColor(android.R.color.white));
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        int padding = Math.round(4 * getContext().getResources().getDisplayMetrics().density);
        view.setPadding(0, padding, 0, padding);
        parent.addView(view);
        return view;
    }

    // The user or Android turned it off
    private static void strikeThrough(TextView view, boolean strike) {
        int flags = view.getPaintFlags();
        view.setPaintFlags(strike ? flags | Paint.STRIKE_THRU_TEXT_FLAG : flags & ~Paint.STRIKE_THRU_TEXT_FLAG);
    }
}
