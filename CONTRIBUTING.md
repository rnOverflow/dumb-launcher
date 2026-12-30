# Contributing

Thanks for helping. Bug reports, ideas, design feedback, testing on your phone and code are all welcome.

## Report a bug or suggest something

[Open an issue](https://github.com/rnOverflow/dumb-launcher/issues/new/choose). For a bug, say which phone and Android version you have, and what you did before it went wrong.

## Change the code

1. Pick an [open issue](https://github.com/rnOverflow/dumb-launcher/issues) and comment that you're taking it. [Good first issues](https://github.com/rnOverflow/dumb-launcher/labels/good%20first%20issue) are small and say where to look. For a new feature, open an issue first, so you don't build something that doesn't fit.
2. Fork the repository and make a branch.
3. Make the change. Keep it to one thing.
4. Run the tests and try the app on a phone or emulator:

   ```bash
   ./gradlew testDebugUnitTest assembleRelease
   ```

5. Open a pull request. Say what changed and why, and add before and after screenshots if anything looks different.

You need Java 17 and the Android SDK (platform 35). Your build is signed with your own debug key, so uninstall the released app before installing it. Save a backup in the app first.

## What fits

The app should stay quiet and simple. A change is likely to be accepted if it keeps to these:

- **Offline.** No internet permission.
- **Free.** No ads, purchases, accounts or tracking.
- **Text first.** No app icons on the home screen.
- **Light.** No libraries beyond AndroidX. Ask before adding any permission.
- **Optional.** Extras are off until someone turns them on.

## Finding your way around

The code is in `app/src/main/kotlin/dev/dumblauncher`.

| File | What it does |
|---|---|
| `MainActivity.kt` | Home, all apps, the wait and the pages |
| `AppList.kt`, `Apps.kt` | Finding, sorting and searching apps |
| `Settings.kt` | Everything the app saves |
| `Days.kt`, `DaysBlock.kt` | Logging on and off, and your days over time |
| `CalendarBlock.kt`, `PhoneCalendar.kt` | The calendar page |
| `Look.kt` | Moods, light and dark |

Text people see goes in `app/src/main/res/values/strings.xml`. If you change logic that doesn't need a phone, such as search or dates, add a unit test in `app/src/test`.

## Licence

By contributing, you agree that your work is shared under the project's [GPL-3.0 licence](LICENSE).
