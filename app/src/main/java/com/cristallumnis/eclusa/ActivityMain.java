// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.Manifest;
import android.app.AlertDialog;
import android.app.LocaleConfig;
import android.app.LocaleManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.icu.text.DisplayContext;
import android.icu.text.LocaleDisplayNames;
import android.icu.util.ULocale;
import android.net.Uri;
import android.net.VpnService;
import android.os.Bundle;
import android.os.LocaleList;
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

import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ActivityMain extends AppListActivity {

    private static final int CONSENT = 1; // to be the VPN

    // To block Google Play services, which needs a confirmation: see Widget2Provider
    static final String EXTRA_BLOCK_PUSH_SERVICE = "blockPushService";

    private AlertDialog question = null; // that the user reads now, see askNext()
    private boolean starting = false; // the user wants the firewall on, but there may be more to ask first

    private static final String STARTING = "starting"; // when Android starts this screen again

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        findViewById(R.id.activity_main_firewall_icon).setOnClickListener(v -> confirmFirewallStateChange());

        // Without it nobody hears about new apps, or that the firewall is off. Android shows this
        // until the user has decided, and at most twice.
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 0);
        }

        if (savedInstanceState != null) {
            starting = savedInstanceState.getBoolean(STARTING);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean(STARTING, starting);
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

        askNext();
    }

    // What the user has to know or to decide, one thing at a time
    private void askNext() {
        if (question != null) {
            return;
        }
        boolean on = Global.getFirewallState();
        List<AppInfo> newApps = newApps();
        if (!newApps.isEmpty()) {
            showNewApps(newApps);
        } else if ((on || starting) && Global.isDnsWarningNew()) {
            chooseDns();
        } else if (starting) {
            starting = false;
            startFirewall();
        } else if (on && !Global.prefs().getBoolean("settingsAlwaysOnAsked", false) && !ServiceFW.isAlwaysOnVpn()) {
            suggestAlwaysOn(); // once: it is the choice of the user
        } else if (!on && Global.isAskFirst()) {
            confirmFirewallStateChange();
        }
    }

    private void ask(AlertDialog.Builder dialog, Runnable answered) {
        if (question != null) {
            return; // two quick taps
        }
        question = dialog.setOnDismissListener(d -> {
            question = null;
            answered.run();
            askNext();
        }).show();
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
        boolean on = Global.getFirewallState();
        ask(new AlertDialog.Builder(this)
                .setTitle(on ? R.string.disable_firewall : R.string.enable_firewall)
                .setMessage(on ? R.string.disable_firewall_message : R.string.enable_firewall_message)
                .setPositiveButton(android.R.string.ok, (dialog, button) -> {
                    if (on) {
                        Global.sendCommand(Global.FIREWALL_STOP);
                    } else {
                        starting = true;
                    }
                })
                .setNegativeButton(android.R.string.cancel, null),
                () -> {
                    if (Global.isAskFirst()) {
                        Global.setAskFirst(false);
                        Global.setFirewallWanted(false); // until it is on
                    }
                });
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
        ask(new AlertDialog.Builder(this)
                .setTitle(R.string.activity_main_menu_always)
                .setMessage(R.string.always_on_info)
                .setPositiveButton(android.R.string.ok,
                        (dialog, button) -> Global.open(this, new Intent(Settings.ACTION_VPN_SETTINGS)))
                .setNegativeButton(android.R.string.cancel, null),
                () -> Global.prefs().edit().putBoolean("settingsAlwaysOnAsked", true).apply());
    }

    // Safe, or without the warnings of Android about private DNS. It stays blocked unless the user allows it
    private void chooseDns() {
        ask(new AlertDialog.Builder(this)
                .setTitle(R.string.activity_main_menu_dns)
                .setMessage(R.string.dns_info)
                .setPositiveButton(R.string.dialog_block, null)
                .setNegativeButton(R.string.dialog_allow, (dialog, button) -> Global.setBlocksDns(false)),
                Global::setDnsAsked);
    }

    // Android keeps the choice, also has it in its own settings, and starts our screens again in that language
    private void chooseLanguage() {
        LocaleManager android = getSystemService(LocaleManager.class);
        LocaleList supported = new LocaleConfig(this).getSupportedLocales();
        List<Locale> languages = new ArrayList<>();
        for (int i = 0; i < supported.size(); i++) {
            languages.add(supported.get(i));
        }
        languages.sort((a, b) -> Collator.getInstance(Locale.ROOT).compare(nameOf(a), nameOf(b)));

        List<String> names = new ArrayList<>();
        names.add(getString(R.string.language_system));
        int selected = 0;
        LocaleList chosen = android.getApplicationLocales();
        for (Locale language : languages) {
            names.add(nameOf(language));
            if (!chosen.isEmpty() && language.getLanguage().equals(chosen.get(0).getLanguage())) {
                selected = names.size() - 1;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.activity_main_menu_language)
                .setSingleChoiceItems(names.toArray(new String[0]), selected, (dialog, option) -> {
                    dialog.dismiss();
                    android.setApplicationLocales(option == 0
                            ? LocaleList.getEmptyLocaleList() : new LocaleList(languages.get(option - 1)));
                })
                .show();
    }

    // As its speakers write it, or they would not find it in a language that they do not read
    private static String nameOf(Locale language) {
        return LocaleDisplayNames.getInstance(ULocale.forLocale(language),
                DisplayContext.CAPITALIZATION_FOR_BEGINNING_OF_SENTENCE).localeDisplayName(language);
    }

    @Override
    void prepareMenu(PopupMenu popup) {
        Menu menu = popup.getMenu();
        menu.findItem(R.id.action_boot).setChecked(Global.settingsEnableBoot);
        menu.findItem(R.id.action_autofw).setChecked(Global.blocksNewApps());
        menu.findItem(R.id.action_dns).setVisible(Global.hasPrivateDns()).setChecked(Global.blocksDns());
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
        } else if (id == R.id.action_dns) {
            if (Global.blocksDns()) {
                chooseDns();
            } else {
                Global.setBlocksDns(true);
            }
        } else if (id == R.id.action_subnet) {
            enterSubnet();
        } else if (id == R.id.action_apps_sort) {
            sortOptionPicker();
        } else if (id == R.id.action_logs) {
            startActivity(new Intent(this, ActivityLogs.class));
        } else if (id == R.id.action_language) {
            chooseLanguage();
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
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_toggleAll)
                .setMessage(systemApps ? R.string.dialog_toggleAll_message_system : R.string.dialog_toggleAll_message)
                .setPositiveButton(R.string.dialog_blockAll, (dialog, button) -> setAll(Rules.BLOCKED))
                .setNeutralButton(R.string.dialog_allowAll, (dialog, button) -> setAll(Rules.ALLOWED))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void setAll(int fw) {
        List<Integer> uids = new ArrayList<>();
        AppInfo push = null;
        for (AppInfo app : apps()) {
            if (app.push && Rules.isBlocked(fw) && !Rules.isBlocked(app.fw)) {
                push = app;
            } else {
                uids.add(app.UID2);
            }
        }
        Global.setApps(uids, fw);
        adapter.notifyDataSetChanged();
        if (push != null) {
            tapped(push); // this asks first
        }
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
        askNext();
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

    private static List<AppInfo> newApps() {
        List<AppInfo> apps = new ArrayList<>();
        for (AppInfo app : Global.appListFW.values()) {
            if (Rules.isNew(app.fw)) {
                apps.add(app);
            }
        }
        AppInfo.sort(apps, AppInfo.SORT_NAME);
        return apps;
    }

    // They stay new until the user closes this
    private void showNewApps(List<AppInfo> apps) {
        Global.notificationManager.cancel(Global.NOTIFICATION_NEW_APPS);

        ListView list = new ListView(this);
        AppInfoAdapter[] adapter = new AppInfoAdapter[1]; // it needs itself
        adapter[0] = new AppInfoAdapter(this, app -> Global.toggleApp(this, app, adapter[0]::notifyDataSetChanged));
        adapter[0].setApps(apps);
        list.setAdapter(adapter[0]);
        list.setDivider(null);
        int padding = Math.round(16 * getResources().getDisplayMetrics().density);
        list.setPadding(padding, 0, padding, 0);
        ask(new AlertDialog.Builder(this)
                .setTitle(R.string.new_apps)
                .setView(list)
                .setPositiveButton(android.R.string.ok, null),
                () -> {
                    apps.forEach(Global::setKnown);
                    this.adapter.notifyDataSetChanged();
                });
    }
}
