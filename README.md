<img src="metadata/en-US/images/icon.png" alt="" height="96">

# Eclusa Firewall

*Eclusa* is Portuguese for the lock on a canal: a gate that only opens when you say so.

Blocks apps from the Internet, on any Android phone from Android 5 to 17. No root, no ads, no accounts.

<img src="metadata/en-US/images/phoneScreenshots/1.png" alt="The list of apps, with the ones that are blocked in red" height="320">

- **It cannot send anything anywhere.** The app has no Internet permission.
- **New apps are blocked** when you install them, until you allow them.
- **It does not look at your traffic.** Apps that you allow use the network as if the firewall was not there.

## How it works

Android lets one app act as a VPN. This one puts the apps that you block in a tunnel that leads nowhere, and leaves the others alone. That is why Android shows a VPN icon while the firewall is on, although there is no VPN server.

## How to use it

Tap the circle next to an app: a green check is allowed, a red bar is blocked. Tap the shield at the top to turn the firewall on or off. The apps you already had are allowed until you block them.

| Menu | What it does |
|---|---|
| View System Apps | Shows the apps that came with the phone. Some of them need the network for the phone to work |
| Allow/Block All | Allows or blocks every app in the list. Blocking leaves out Google Play services, see *Notifications* |
| Allow Local | Lets blocked apps reach one local network, for instance `192.168.1.0/24` |
| Sort View | By name, or with the allowed or the blocked apps first |
| Firewall on Boot | Turns the firewall on again when the phone starts, if you had it on. Since Android 7 that is before you unlock the phone. On unless you turn it off |
| Firewall New Apps | Blocks new apps until you allow them. On unless you turn it off |
| Always on... | Opens the VPN settings of Android. Turn on *Always-on VPN* there, and Android starts the firewall too, as soon as you unlock the phone |
| Refresh Apps | Reads the list of installed apps again |
| View Logs | What the firewall did. You can share it if you report a problem |

There are two widgets, one for the firewall and one for a single app, and a tile for the quick settings.

**Leave *Block connections without VPN* off** in the settings of Android. The apps that you allow do not use the VPN, so Android would block them too.

## Notifications

Most apps do not fetch their own notifications: Google Play services does it for all of them. If it is blocked, the apps that you allow go silent too. So *Block All* leaves it out, the list says what it is for, and the firewall asks before it blocks it. It is under *View System Apps*, and you can still block it.

It gives blocked apps no Internet access. They may still show a notification that Google Play services received for them.

## What it cannot do

No firewall without root can do everything. This one:

- blocks all the traffic of an app or none of it. It cannot block one site, or only the ads;
- cannot run together with a VPN: Android allows one at a time. If another one starts, the firewall turns off and tells you;
- blocks apps that share an Android user ID together;
- only covers the profile where you install it, not a work profile;
- lets blocked apps out for a moment when the rules change, when a new app has just been installed, and while Android restarts the firewall;
- cannot block anything before Android starts it. When the phone starts, an app that Android starts before you unlock the phone, such as a messenger or an alarm clock, can be faster. Other apps have to wait until you unlock it. Without a PIN, a password or a pattern the phone unlocks itself, and any app can be faster;
- cannot stop what others fetch for a blocked app. Google Play services, for instance, gets notifications and ads for many apps;
- cannot fix Android: since Android 16, [any app can send a little traffic outside of any VPN](https://mullvad.net/en/blog/2026/5/12/any-app-on-recent-android-versions-can-leak-certain-traffic).

It keeps ordinary apps off the network. Do not count on it against an app that was made to get around it.

## Permissions

| Permission | Why |
|---|---|
| See all apps (`QUERY_ALL_PACKAGES`) | It can only block the apps that it can see. Since Android 11 some are hidden without this permission: they would not be in the list, would not be blocked, and you would not know |
| Show notifications | To tell you about new apps, and if the firewall stops |
| Start with the phone | For *Firewall on Boot* |
| Foreground service | So that Android keeps the firewall running |

The list of your apps stays on your phone. It can only leave if you share the logs yourself. A test checks the permissions on every change, and fails if anything adds Internet access.

## Build it

You need Java 21 and the Android SDK.

```bash
./gradlew testDebugUnitTest assembleDebug
```

The APK ends up in `app/apks`.

## Licence and origin

[Apache License 2.0](LICENSE). Based on version 66 of Karma Firewall by StarGW, from August 2024. Files that have changed since then say so at the top.

The app speaks 49 languages, one version of each: the 16 most spoken languages of the world, and the main official languages of the countries of Europe. The translations into German (khwolf), French (Calvineries), Hungarian (hevesij), Russian and Ukrainian are from people. The others were made with AI, and no native speaker has checked them yet: corrections are welcome.
