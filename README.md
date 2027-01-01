<p align="center"><img src="docs/hero.jpg" alt="Eclusa Firewall: the list of apps, and its widgets on the home screen" width="100%"></p>

# Eclusa Firewall

**Blocks apps from the Internet, on any phone or tablet with Android 14 or newer.** No root, no internet access, no ads, no accounts.

*Eclusa* is a Portuguese word for the lock on a water canal: a gate that only opens when you say so.

- **Eclusa Firewall has no Internet access.** It cannot send anything, anywhere.
- **New apps are blocked by default** when you install them, and until you allow them.
- **It comes back (restarts) by itself** after a phone restart, before you unlock the phone, and before the apps that start with it.
- **It does not look at your traffic.** Apps that you allow use the network as if the firewall was not there.
- **It keeps no logs, none.** Unless you turn them on.

<p align="center"><img src="docs/screens.jpg" alt="Tap an app to block it. New apps start blocked. Widgets for the firewall and for single apps" width="100%"></p>

## Download

**Requires Android 14 or newer.**

Get the APK from the [latest release](../../releases/latest), open it on the phone, and let Android install it. It asks once if your browser may install apps. A newer version installs over it and keeps your choices.

To check that an APK is ours, compare the SHA-256 fingerprint of its certificate, for instance with `apksigner verify --print-certs`:

```text
43:14:BD:E3:79:E6:47:05:DF:2A:F8:E6:90:C6:BC:B1:0D:AF:FB:CE:BF:65:AA:CF:18:08:BE:EF:F9:CC:C9:68
```

## How to use it

1. Tap the shield at the top to turn the firewall ON. Android asks once if it may act as a VPN.
2. Turn on *Always-on VPN* when the app suggests it. Only you can do that, in the settings of Android, and then no other VPN app can replace the firewall. **Leave *Block connections without VPN* OFF**, or the apps that you allow will have no internet access too.
3. Tap an app to block it: a red bar is blocked, a green check is allowed. The apps that you already had are allowed until you block them.

There are two widget types, one for the firewall and one for single apps, and a tile for the quick settings. The widget of an app has its icon and its name, with our shield on the corner: **in color** if that app can use the Internet, **gray** if it is blocked. 

Warning: While the firewall is OFF no app is blocked, and every widget is gray. Keep it ON.

| Menu | What it does |
|---|---|
| View System Apps | Shows all the apps that came with the phone. Some of them need network access for the phone to work |
| Allow/Block All | Allows or blocks every app in the list. It asks before it blocks Google Play services, see [Notifications](#notifications) |
| Allow Local | Lets blocked apps reach one local network, for instance `192.168.1.0/24` |
| Firewall on Boot | Turns the firewall on again when the phone starts. Keep this ON |
| Firewall New Apps | Blocks new apps until you allow them. |
| Always-on VPN | Shows if it is on, and how to turn it on. Keep this ON |
| Refresh Apps | Reads the installed apps again, and puts the list in order |
| Sort View | By name, or with the allowed or the blocked apps first |
| View Logs | Off until you choose a level in the menu of that screen |
| Language | The language of the app, if you want to choose another one than the phone has |
| Help | Opens this page |

## How it works

Android lets one app act as a VPN. Eclusa Firewall puts the apps that you block in a tunnel that leads nowhere, and leaves the others alone. That is why Android shows a VPN icon while the firewall is on, although there is no VPN server.

## Notifications

Most apps do not fetch their own notifications: Google Play services does it for all of them. If it is blocked, the apps that you allow can go silent. So the firewall asks before it blocks it, also after a *Block All*. Google Play is under *View System Apps*, and you can still block it there.

The firewall gives blocked apps no Internet access, but they may still show a notification, if Google Play isn't blocked.

## Private DNS

A blocked app cannot connect to any server, and it cannot look up server names either. 

If you have set a private DNS provider in Android, such as Cloudflare, Android tests it through the firewall each time you allow or block an app. Eclusa Firewall lets nothing through, so Android warns you: "Private DNS server cannot be accessed". **You can safely ignore that message.**

## What it cannot do

No firewall without root can do everything. This one:

- blocks all the traffic of an app or none of it. It cannot block one site, or only the ads;
- cannot run together with another VPN: Android only allows one VPN at a time. If another one starts, the firewall turns off and warns you;
- cannot block anything before Android starts it, but Eclusa Firewall is UP before all the apps that ask to start with the phone;
- lets blocked apps out for a brief moment when the rules change.

Remember: Eclusa Firewall only covers the profile where you install it, not a separate work profile or a private space such as Samsung's Knox Secure Folder. To block apps in those spaces, you should also install it in all of them. In the private space of Android 15 or newer, apps cannot start by themselves. Turn on *Always-on VPN* there too, or the firewall stays OFF after a restart.

If you do not trust an app, uninstall it. Eclusa Firewall keeps apps offline, but malicious apps look for ways around any firewall, such as flaws in Android itself. Keep your phone up to date.

## Permissions

| Permission | Why |
|---|---|
| See all apps (`QUERY_ALL_PACKAGES`) | Android hides some apps. Without this permission they would not be in the list, would not be blocked, and you would not know about them |
| Start with the phone | Turns the firewall ON again when the phone starts, *Firewall on Boot* |
| Foreground service | So that the firewall keeps running while your phone is on |
| Show notifications | To tell you about new apps, and if the firewall stops |

## Languages

Eclusa Firewall speaks 49 languages. It uses the one of your phone, or the one that you choose in its menu.

## Build it

You need Java 21 and the Android SDK.

```bash
./gradlew testDebugUnitTest assembleDebug
```

The APK ends up in `app/apks`. GitHub also builds one after every merge, to try it, and adds one to every release: see [build.yml](.github/workflows/build.yml).

## License

[Apache License 2.0](LICENSE). Files that were modified for Eclusa Firewall say so at the top.

© 2026 Cristallumnis, Lda.
