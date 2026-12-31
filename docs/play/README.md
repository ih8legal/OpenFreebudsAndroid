# Google Play: what to enter where

For a **personal account created after 13 November 2023**, Google requires a closed test with at least 12 testers who
stay opted in for 14 days in a row before the app can go public
([testing requirements](https://support.google.com/googleplay/android-developer/answer/14151465)), and a check that the
owner has an Android phone that is **not rooted**
([device verification](https://support.google.com/googleplay/android-developer/answer/14316361)).

Menu names in Play Console change now and then; the questions stay much the same.

## 1. Create the app

| Field | Answer |
|---|---|
| App name | `OpenFreebuds Android` |
| Default language | English (United States) |
| App or game | App |
| Free or paid | Free (cannot be changed to paid later) |

## 2. App content

| Form | Answer |
|---|---|
| Privacy policy | `https://github.com/ih8legal/OpenFreebudsAndroid/blob/main/PRIVACY.md` |
| Ads | No, my app does not contain ads |
| App access | All functionality is available without special access (there is no login) |
| Content rating | Category "All other app types"; every question No |
| Target audience | 18 and over; not appealing to children |
| Data safety | Does your app collect or share any of the required user data types? **No** |
| Advertising ID | No |
| Government, financial, health, news | No / none of these |

These answers are true for the current app: it has no internet permission and no third-party SDKs that send data. Check
them again if that ever changes.

## 3. Store listing

| Field | Source |
|---|---|
| Short description | [`short_description.txt`](../../fastlane/metadata/android/en-US/short_description.txt) |
| Full description | [`full_description.txt`](../../fastlane/metadata/android/en-US/full_description.txt) |
| App icon | [`icon-512.png`](icon-512.png) (square; Play rounds the corners itself) |
| Feature graphic | [`featureGraphic.png`](../../fastlane/metadata/android/en-US/images/featureGraphic.png) |
| Phone screenshots | the files in [`phoneScreenshots`](../../fastlane/metadata/android/en-US/images/phoneScreenshots) |
| Category | Tools |

Keep "HUAWEI" and "HONOR" out of the app name and the graphics, and keep the "unofficial" notice in the description. New
screenshots must not show serial numbers or Bluetooth addresses.

## 4. Closed test

1. *Testing > Closed testing*: open the track, choose the countries, add the testers (an email list or a Google Group).
2. Create a release and upload the `.aab` from the newest [GitHub release](../../../../releases). It must be
   1.1.1 or newer: older versions do not show the privacy policy in the app, which Google Play requires.
3. **App signing** is decided on this first upload. The default lets Google create the key that users' copies are signed
   with. Copies from Play and from GitHub/Obtainium then have different signatures: a phone that has one must uninstall it
   before installing the other. This choice is hard to change later.
4. Send the release for review. When it is approved, send the opt-in link to the testers.

Only a closed test counts. The 14 days need 12 people opted in at the same time without a break, so invite 15 to 20.

### Invitation for testers

> I made an Android app that controls HUAWEI and HONOR earbuds without the official app: noise cancellation from Quick
> Settings, battery levels, gestures and equalizer. Google wants 12 people to test it for 14 days before I can publish it.
>
> 1. Open this link on your Android phone and tap "Become a tester": LINK
> 2. Install the app from Google Play and keep it installed for at least 14 days. Please do not leave the test early.
> 3. If you have HUAWEI or HONOR earbuds, use it with them and tell me the model and what does or does not work. If you do
>    not, just tell me whether it installs, opens and is easy to understand.
>
> The app is free and open source, has no ads and collects no data. If you already have it from GitHub or Obtainium,
> uninstall that version first.

## 5. Apply for production

After 14 days the dashboard offers *Apply for production*, with questions about the closed test, the app and its
readiness. Answer from what really happened, so note during the test who tested which model, what they reported and what
was changed because of it.
