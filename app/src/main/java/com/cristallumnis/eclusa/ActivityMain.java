// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.net.VpnService;
import android.os.Bundle;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class ActivityMain extends AppListActivity {

    private static final int CONSENT = 1; // to be the VPN

    // To block Google Play services, which needs a confirmation: see Widget2Provider
    static final String EXTRA_BLOCK_PUSH_SERVICE = "blockPushService";

    private AlertDialog newApps = null;
    private AlertDialog alwaysOn = null;
    private AlertDialog firewall = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        findViewById(R.id.activity_main_firewall_icon).setOnClickListener(v -> confirmFirewallStateChange());

        // Without it nobody hears about new apps, or that the firewall is off. Android shows this
        // until the user has decided, and at most twice.
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 0);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    @Override
    int title() {
        return R.string.app_name;
    }

    @Override
    int menu() {
        return R.menu.menu_main;
    }

    @Override
    protected void onResume() {
        super.onResume();
        Global.notificationManager.cancel(Global.NOTIFICATION_OFF); // this screen says so too
    }

    @Override
    void firewallChanged() {
        boolean on = Global.getFirewallState();
        ImageView shield = findViewById(R.id.activity_main_firewall_icon);
        shield.setImageResource(on ? R.drawable.ic_shield_on : R.drawable.ic_shield_off);
        shield.setContentDescription(getString(on ? R.string.notify_firewall_on : R.string.notify_firewall_off));

        TextView message = findViewById(R.id.activity_main_firewall_message);
        message.setText(getFirewallOffMessage());
        message.setVisibility(on ? View.GONE : View.VISIBLE);

        // Once: it is the choice of the user. And one thing at a time
        if (on && (newApps == null) && !Global.prefs().getBoolean("settingsAlwaysOnAsked", false)
                && !ServiceFW.isAlwaysOnVpn()) {
            suggestAlwaysOn();
        }
        if (!on && (newApps == null) && Global.isAskFirst()) {
            confirmFirewallStateChange();
        }
    }

    // The shield is part of the text, so that it can go on in a second line in any language
    private CharSequence getFirewallOffMessage() {
        int size = Math.round(24 * getResources().getDisplayMetrics().density);
        Drawable shield = getDrawable(R.drawable.ic_shield_off);
        shield.setBounds(0, 0, size, size);

        SpannableStringBuilder message = new SpannableStringBuilder(getString(R.string.firewall_start_part1));
        message.append("  ");
        int position = message.length();
        message.append("\uFFFC  ").append(getString(R.string.firewall_start_part2));
        message.setSpan(new ImageSpan(shield), position, position + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return message;
    }

    private void confirmFirewallStateChange() {
        if (firewall != null) {
            return;
        }
        boolean on = Global.getFirewallState();
        firewall = new AlertDialog.Builder(this)
                .setTitle(on ? R.string.disable_firewall : R.string.enable_firewall)
                .setMessage(on ? R.string.disable_firewall_message : R.string.enable_firewall_message)
                .setPositiveButton(android.R.string.ok, (dialog, button) -> {
                    if (on) {
                        Global.sendCommand(Global.FIREWALL_STOP);
                    } else {
                        startFirewall();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .setOnDismissListener(dialog -> {
                    firewall = null;
                    if (Global.isAskFirst()) {
                        Global.setAskFirst(false);
                        Global.setFirewallWanted(false); // until it is on
                    }
                })
                .show();
    }

    // The first time, or after another VPN, Android asks the user first
    private void startFirewall() {
        Intent consent = VpnService.prepare(this);
        if (consent == null) {
            Global.sendCommand(Global.FIREWALL_START);
            return;
        }
        try {
            startActivityForResult(consent, CONSENT);
        } catch (ActivityNotFoundException e) {
            Global.cannotOpen(this, e); // some TVs do not let any app be a VPN
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if ((requestCode == CONSENT) && (resultCode == RESULT_OK)) {
            Global.sendCommand(Global.FIREWALL_START);
        }
    }

    // Android leaves it to the user, and has no screen that goes straight to this option
    private void suggestAlwaysOn() {
        if (alwaysOn != null) {
            return;
        }
        alwaysOn = new AlertDialog.Builder(this)
                .setTitle(R.string.activity_main_menu_always)
                .setMessage(R.string.always_on_info)
                .setPositiveButton(android.R.string.ok,
                        (dialog, button) -> Global.open(this, new Intent(Settings.ACTION_VPN_SETTINGS)))
                .setNegativeButton(android.R.string.cancel, null)
                .setOnDismissListener(dialog -> {
                    Global.prefs().edit().putBoolean("settingsAlwaysOnAsked", true).apply();
                    alwaysOn = null;
                })
                .show();
    }

    @Override
    void prepareMenu(PopupMenu popup) {
        Menu menu = popup.getMenu();
        menu.findItem(R.id.action_boot).setChecked(Global.settingsEnableBoot);
        menu.findItem(R.id.action_autofw).setChecked(Global.blocksNewApps());
        menu.findItem(R.id.action_always).setChecked(ServiceFW.isAlwaysOnVpn());
        String subnet = Global.getSubnet();
        menu.findItem(R.id.action_subnet).setTitle(getString(R.string.activity_main_menu_subnet)
                + (subnet.isEmpty() ? getString(R.string.subnet_none) : subnet));
    }

    @Override
    boolean menuTapped(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_apps_toggle) {
            toggleAll();
        } else if (id == R.id.action_boot) {
            Global.setEnableBoot(!Global.settingsEnableBoot);
        } else if (id == R.id.action_always) {
            if (Global.getFirewallState()) {
                suggestAlwaysOn();
            } else {
                // Android only lists apps that the user has let be a VPN. Once it is on, we ask
                Global.prefs().edit().remove("settingsAlwaysOnAsked").apply();
                confirmFirewallStateChange();
            }
        } else if (id == R.id.action_autofw) {
            Global.setBlocksNewApps(!Global.blocksNewApps());
            if (Global.blocksNewApps()) {
                Global.infoMessage(this, R.string.dialog_warning, getString(R.string.notify_autofw));
            }
        } else if (id == R.id.action_subnet) {
            enterSubnet();
        } else if (id == R.id.action_apps_sort) {
            sortOptionPicker();
        } else if (id == R.id.action_logs) {
            startActivity(new Intent(this, ActivityLogs.class));
        } else if (id == R.id.action_help) {
            showHelp();
        } else {
            return super.menuTapped(item);
        }
        return true;
    }

    // In the browser: we have no Internet permission, and say nothing about the user or the app
    private void showHelp() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(Global.HELP_URL)));
        } catch (ActivityNotFoundException e) {
            Global.infoMessage(this, R.string.activity_main_menu_help, Global.HELP_URL);
        }
    }

    private void enterSubnet() {
        View view = View.inflate(this, R.layout.dialog_subnet, null);
        EditText[] fields = {view.findViewById(R.id.subnet1), view.findViewById(R.id.subnet2),
                view.findViewById(R.id.subnet3), view.findViewById(R.id.subnet4), view.findViewById(R.id.subnetMask)};
        String subnet = Global.getSubnet();
        String[] numbers = (subnet.isEmpty() ? "10.0.0.0/24" : subnet).split("[./]");
        for (int i = 0; i < Math.min(fields.length, numbers.length); i++) {
            fields[i].setText(numbers[i]);
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_subnet)
                .setMessage(R.string.dialog_subnet_message)
                .setView(view)
                .setPositiveButton(R.string.dialog_allow, null)
                .setNeutralButton(R.string.dialog_clear, (d, button) -> Global.setSubnet(""))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
        // Not as above, or the dialog closes although there is a mistake in it
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String entered = readSubnet(fields);
            if (entered == null) {
                Toast.makeText(this, R.string.dialog_subnet_invalid, Toast.LENGTH_SHORT).show();
            } else {
                Global.setSubnet(entered);
                dialog.dismiss();
            }
        });
    }

    // Returns null if a number is missing or out of range. A mask of 0 would let blocked apps go anywhere
    private static String readSubnet(EditText[] fields) {
        int[] numbers = new int[fields.length];
        for (int i = 0; i < fields.length; i++) {
            boolean mask = i == 4;
            try {
                numbers[i] = Integer.parseInt(fields[i].getText().toString());
            } catch (NumberFormatException e) {
                return null;
            }
            if ((numbers[i] > (mask ? 32 : 255)) || (mask && (numbers[i] == 0))) {
                return null;
            }
        }
        return numbers[0] + "." + numbers[1] + "." + numbers[2] + "." + numbers[3] + "/" + numbers[4];
    }

    @Override
    void tapped(AppInfo app) {
        Global.toggleApp(this, app, adapter::notifyDataSetChanged);
    }

    private void toggleAll() {
        StringBuilder message = new StringBuilder(getString(
                systemApps ? R.string.dialog_toggleAll_message_system : R.string.dialog_toggleAll_message));
        for (AppInfo app : apps()) {
            if (app.push) {
                message.append("\n\n").append(getString(R.string.dialog_toggleAll_push, app.name));
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_toggleAll)
                .setMessage(message)
                .setPositiveButton(R.string.dialog_blockAll, (dialog, button) -> setAll(Rules.BLOCKED))
                .setNeutralButton(R.string.dialog_allowAll, (dialog, button) -> setAll(Rules.ALLOWED))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void setAll(int fw) {
        List<Integer> uids = new ArrayList<>();
        for (AppInfo app : apps()) {
            // The user has to choose that one by itself, see Global.toggleApp()
            if (!app.push || !Rules.isBlocked(fw)) {
                uids.add(app.UID2);
            }
        }
        Global.setApps(uids, fw);
        adapter.notifyDataSetChanged();
    }

    private void sortOptionPicker() {
        SharedPreferences prefs = Global.prefs();
        new AlertDialog.Builder(this)
                .setTitle(R.string.sort_option_set)
                .setSingleChoiceItems(R.array.sortOptionsNew, prefs.getInt("settingsSortOption", AppInfo.SORT_NAME),
                        (dialog, option) -> {
                            prefs.edit().putInt("settingsSortOption", option).apply();
                            showApps();
                            dialog.dismiss();
                        })
                .show();
    }

    @Override
    void appsChanged() {
        super.appsChanged();
        showNewApps();
        blockPushService();
    }

    // The user tapped on its widget
    private void blockPushService() {
        for (AppInfo app : Global.appListFW.values()) {
            if (app.push && getIntent().hasExtra(EXTRA_BLOCK_PUSH_SERVICE)) {
                getIntent().removeExtra(EXTRA_BLOCK_PUSH_SERVICE); // ask once
                if (!Rules.isBlocked(app.fw)) {
                    tapped(app);
                }
            }
        }
    }

    // They stay new until the user closes this
    private void showNewApps() {
        List<AppInfo> apps = new ArrayList<>();
        for (AppInfo app : Global.appListFW.values()) {
            if (Rules.isNew(app.fw)) {
                apps.add(app);
            }
        }
        if (apps.isEmpty() || (newApps != null)) {
            return;
        }
        AppInfo.sort(apps, AppInfo.SORT_NAME);
        Global.notificationManager.cancel(Global.NOTIFICATION_NEW_APPS);

        ListView list = new ListView(this);
        AppInfoAdapter[] adapter = new AppInfoAdapter[1]; // it needs itself
        adapter[0] = new AppInfoAdapter(this, app -> Global.toggleApp(this, app, adapter[0]::notifyDataSetChanged));
        adapter[0].setApps(apps);
        list.setAdapter(adapter[0]);
        list.setDivider(null);
        int padding = Math.round(16 * getResources().getDisplayMetrics().density);
        list.setPadding(padding, 0, padding, 0);
        newApps = new AlertDialog.Builder(this)
                .setTitle(R.string.new_apps)
                .setView(list)
                .setPositiveButton(android.R.string.ok, null)
                .setOnDismissListener(dialog -> {
                    apps.forEach(Global::setKnown);
                    newApps = null;
                    this.adapter.notifyDataSetChanged();
                    firewallChanged(); // may have something to ask
                })
                .show();
    }
}
