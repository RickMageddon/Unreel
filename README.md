# Unreel

An Android app that takes the endless feeds out of social media and leaves the useful parts: messages, Stories, search and profiles.

## What it does

**In the real apps**

| App | What Unreel can do |
| --- | --- |
| Instagram | Hide the Reels button, close Reels, allow Reels sent to you in a chat, hide Search and Explore |
| YouTube | Hide the Shorts button and close Shorts |
| TikTok | Block the whole app (on by default) |
| Facebook, Snapchat (beta) | Hide and close Reels / Spotlight |

Every app can also be blocked as a whole.

**Unreel's own Instagram and YouTube.** The mobile websites inside Unreel, with Reels, Shorts, suggested posts, ads and the Explore grid removed. Each filter is a switch. Instagram supports up to 10 accounts.

**Daily allowance.** A number of minutes per app per day; after that it locks until midnight. Time in the app and in Unreel's own version counts together.

**Post Mode.** Unlocks an app completely for 5 to 60 minutes and locks it again by itself.

**Sleep Mode.** Repeats every day: social apps lock during wind-down and in the morning, and overnight everything locks except the essential apps you choose. Phone, text messages, alarm clock and settings always work.

## How it works

- `ReelsBlockerService` is an [Accessibility service](https://developer.android.com/guide/topics/ui/accessibility/service). It looks for the feeds listed in `SocialApp.kt`, covers their buttons, leaves them when they open, counts time and opens `BlockActivity` for locked apps. The decision whether an app is locked is in `Rules.kt`.
- `BrowserActivity` shows the websites in a WebView and runs `assets/filter.js` before each page.
- There is no server, no analytics and no advertising. Unreel only goes online to load Instagram and YouTube inside the app. Logins stay in the WebView on the phone.

## Install

1. Download `Unreel.apk` from the [latest release](../../releases/latest). Every push builds, tests and publishes a new release automatically. Or build it yourself:
   ```sh
   ./gradlew testReleaseUnitTest assembleRelease
   # → app/build/outputs/apk/release/app-release.apk
   ```
2. Install the APK on your phone (allow installing from unknown sources).
3. Open Unreel and follow the setup on screen, in English or Dutch.

## Updating without uninstalling

Android only installs an update if it is signed with the same key as the installed app. Without setup, each automatic build gets a new throwaway key, so you have to uninstall the old version first. To fix that, create a key once and store it as repository secrets (Settings → Secrets and variables → Actions):

```sh
keytool -genkeypair -keystore release.keystore -alias unreel -keyalg RSA -keysize 2048 -validity 36500 -dname "CN=Unreel"
base64 -w0 release.keystore   # → value for KEYSTORE_BASE64
```

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | output of the `base64` command |
| `KEYSTORE_PASSWORD` | the password you chose in `keytool` |
| `KEY_ALIAS` | `unreel` |

## Limitations

- The feeds are found by the apps' internal names and labels, which change from time to time. If a feed shows up again after an update, `SocialApp.kt` needs updating; for Unreel's own versions that is `filter.js`.
- Videos that play inline in the real Instagram's home feed are not blocked.
- Unreel's own Instagram sends no notifications and can only do what instagram.com can. Use Post Mode for the rest.
- Google may refuse to sign you in to YouTube inside another app. Watching works without signing in.
