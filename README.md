<p align="center"><img src="docs/hero.jpg" alt="Eclusa Firewall: the list of apps, and its widgets on the home screen" width="100%"></p>

# Eclusa Firewall

**Blocks apps from the Internet, on any phone with Android 14 or newer.** No root, no ads, no accounts.

*Eclusa* is Portuguese for the lock on a canal: a gate that only opens when you say so.

- **It cannot send anything anywhere.** The app has no Internet permission.
- **New apps are blocked** when you install them, until you allow them.
- **It comes back by itself** after a restart: before you unlock the phone, and before the apps that start with it.
- **It does not look at your traffic.** Apps that you allow use the network as if the firewall was not there.
- **It keeps no logs** unless you turn them on.

<p align="center"><img src="docs/screens.jpg" alt="Tap an app to block it. New apps start blocked. Widgets for the firewall and for single apps" width="100%"></p>

## Download

**Requires Android 14 or newer.** Android refuses to install it on an older version, and does not always say why.

Get the APK from the [latest release](../../releases/latest), open it on the phone, and let Android install it. It asks once if your browser may install apps. A newer version installs over it and keeps your choices.

To check that an APK is ours, compare the SHA-256 fingerprint of its certificate, for instance with `apksigner verify --print-certs`:

```text
43:14:BD:E3:79:E6:47:05:DF:2A:F8:E6:90:C6:BC:B1:0D:AF:FB:CE:BF:65:AA:CF:18:08:BE:EF:F9:CC:C9:68
```

## How to use it

1. Tap an app to block it: a red bar is blocked, a green check is allowed. The apps that you already had are allowed until you block them.
2. Tap the shield at the top to turn the firewall on. Android asks once if it may act as a VPN.
3. Turn on *Always-on VPN* when the app suggests it. Only you can do that, in the settings of Android, and then no other VPN app can replace the firewall. **Leave *Block connections without VPN* off**, or the apps that you allow lose the Internet too.

There are two widgets, one for the firewall and one for a single app, and a tile for the quick settings. The widget of an app has its icon and its name, with our shield on the corner: **in color** if that app can use the Internet, **gray** if it is blocked. While the firewall is off no app is blocked, and every widget is gray. A tap on a widget asks before it changes anything.

| Menu | What it does |
|---|---|
| View System Apps | Shows the apps that came with the phone. Some of them need the network for the phone to work |
| Allow/Block All | Allows or blocks every app in the list. It asks before it blocks Google Play services too, see [Notifications](#notifications) |
| Allow Local | Lets blocked apps reach one local network, for instance `192.168.1.0/24` |
| Firewall on Boot | Turns the firewall on again when the phone starts, if you had it on. On unless you turn it off |
| Firewall New Apps | Blocks new apps until you allow them. On unless you turn it off |
| Always-on VPN | Shows if it is on, and how to turn it on |
| Sort View | By name, or with the allowed or the blocked apps first |
| Refresh Apps | Reads the installed apps again, and puts the list in order |
| View Logs | What the firewall did. Off until you choose a level in the menu of that screen |
| Language | The language of the app, if you want another one than the phone has |
| Help | Opens this page |

## How it works

Android lets one app act as a VPN. This one puts the apps that you block in a tunnel that leads nowhere, and leaves the others alone. That is why Android shows a VPN icon while the firewall is on, although there is no VPN server.

## Notifications

Most apps do not fetch their own notifications: Google Play services does it for all of them. If it is blocked, the apps that you allow go silent too. So the list says what it is for, and the firewall asks before it blocks it, also after *Block All*. It is under *View System Apps*, and you can still block it.

It gives blocked apps no Internet access. They may still show a notification that Google Play services received for them.

## Private DNS

A blocked app cannot connect to any server, and it cannot look up server names either. Those names show which servers it wants, and an app that was made for it can hide data in them, and get it out that way.

If you have set a private DNS provider in Android, such as Cloudflare, Android tests it through the firewall each time you allow or block an app. The firewall lets nothing through, so Android warns you: "Private DNS server cannot be accessed". **You can safely ignore that.** The apps that you allow are not affected, and keep using your provider.

## What it cannot do

No firewall without root can do everything. This one:

- blocks all the traffic of an app or none of it. It cannot block one site, or only the ads;
- cannot run together with a VPN: Android allows one at a time. If another one starts, the firewall turns off and tells you. After a *Force stop* it asks before it turns on again, so that it does not cut off the other one;
- blocks apps that share an Android user ID together;
- only covers the profile where you install it, not a work profile or a private space. **The second copy of an app that some phones can make, such as with *Dual Messenger* on Samsung, stays online even if you block the app**, because it runs in a profile of its own;
- lets blocked apps out for a moment when the rules change, when a new app has just been installed, and while Android restarts the firewall;
- cannot block anything before Android starts it. It is up before the apps that ask to start with the phone. But Android starts a few things even earlier, such as the keyboard, accessibility services and parts of itself;
- cannot hold back all of Android: some parts of the system may use a network outside of any VPN;
- cannot stop what others fetch for a blocked app. Google Play services, for instance, gets notifications and ads for many apps;
- cannot fix Android: since Android 16, [any app can send a little traffic outside of any VPN](https://mullvad.net/en/blog/2026/5/12/any-app-on-recent-android-versions-can-leak-certain-traffic).

It keeps ordinary apps off the network. Do not count on it against an app that was made to get around it.

## Permissions

| Permission | Why |
|---|---|
| See all apps (`QUERY_ALL_PACKAGES`) | It can only block the apps that it can see. Android hides some without this permission: they would not be in the list, would not be blocked, and you would not know |
| Show notifications | To tell you about new apps, and if the firewall stops |
| Start with the phone | For *Firewall on Boot* |
| Foreground service | So that Android keeps the firewall running |

The list of your apps stays on your phone. It can only leave if you share the logs yourself, or in the backup that Android makes of your settings, if you use that. A test checks the permissions on every change, and fails if anything adds Internet access.

## Languages

The app speaks 49 languages, one version of each. It uses the one of the phone, or the one that you choose in its menu. There are the 16 most spoken languages of the world, and the main official languages of the countries of Europe. Most translations were made with AI, and no native speaker has checked those yet: corrections are welcome.

## Build it

You need Java 21 and the Android SDK.

```bash
./gradlew testDebugUnitTest assembleDebug
```

The APK ends up in `app/apks`. GitHub also builds one after every merge, to try it, and adds one to every release: see [build.yml](.github/workflows/build.yml).

## License

[Apache License 2.0](LICENSE). Files that were modified for Eclusa Firewall say so at the top.

The Android robot in the pictures is reproduced or modified from work created and shared by Google and used according to terms described in the [Creative Commons 3.0 Attribution License](https://creativecommons.org/licenses/by/3.0/).
