# Publishing Duskbrood

## 1. Back up the signing key first

`keystore.properties` and `duskbrood.jks` are git-ignored, so the repository does not hold a copy. Back up both files somewhere private, such as a password manager or an encrypted drive, and never commit them. Anyone who has them can sign builds as you. If you lose them, you cannot update an APK that people installed from outside Google Play. For the Play version, you would have to ask Google to reset the upload key.

## 2. Build

```
./gradlew :app:bundleRelease :app:assembleRelease
```

The bundle for Google Play is `app/build/outputs/bundle/release/app-release.aab`. The APK for direct sharing is `app/build/outputs/apk/release/app-release.apk`. Both are signed only if `keystore.properties` is present. For every later upload to Play, raise `versionCode` in `app/build.gradle.kts`.

## 3. Create the Play Console account

Sign up at https://play.google.com/console/signup, pay the one-time registration fee, and complete identity verification. Verification can take several days, and you cannot publish until it is done.

## 4. Create the app

In Play Console, choose Create app. Enter the title, select Game and Free, and accept the declarations. Then complete the setup tasks on the dashboard. The text and suggested answers are in [store/listing.md](../store/listing.md):

- Store listing: text, a 512 x 512 icon, a 1024 x 500 feature graphic and at least two phone screenshots
- Privacy policy: the public URL of [privacy-policy.md](privacy-policy.md)
- App access, ads, content rating, target audience and data safety

## 5. Upload the bundle

Open a testing track, create a release and upload `app-release.aab`. New apps use Play App Signing: Google holds the key that signs what players install, and `duskbrood.jks` becomes your upload key. With a Google-generated app signing key, the Play version has a different signature from an APK you share yourself, so a player cannot update from one to the other without uninstalling and possibly losing their save. To avoid that, choose to provide your own app signing key before the first release.

## 6. Closed testing

If yours is a personal account created after 13 November 2023, you cannot publish straight to production. You must run a closed test with at least 12 testers who stay opted in for 14 days in a row. Internal testing does not count.

1. Create a closed testing release and add the testers by email list or Google Group.
2. Send them the opt-in link. Each tester must opt in with the Google account they use on Play.
3. Collect feedback and note what you change. The application asks about both.
4. After 14 days, choose Apply for production on the dashboard and answer the questions. Google says its review usually takes seven days or less.

Source: https://support.google.com/googleplay/android-developer/answer/14151465

Because of this, a new personal account needs at least two weeks to reach production, plus review time.

## 7. Production

Once you have access, create a production release, choose the countries, and send it for review. The game goes live after Google approves it.

## Sharing it outside Google Play

You can share the signed `app-release.apk` straight away through GitHub Releases or itch.io. Players must allow installs from their browser or file manager, and Play Protect may show a warning.

Android developer verification can restrict installs of apps from unverified developers on certified Android devices. Google lists protections from 30 September 2026 in Brazil, Indonesia, Singapore and Thailand, starting with participating stores, and a global expansion in 2027. To avoid problems, verify your identity and register the package name `com.duskbrood.game`. Google also offers a limited distribution account for hobbyists, which covers up to 50 devices. Check the current rules at https://developer.android.com/developer-verification.
