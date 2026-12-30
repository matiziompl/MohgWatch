# MohgWatch

MohgWatch is an Android phone app with a Wear OS companion for keeping an eye on blood glucose.
It reads values from **LibreLinkUp** (FreeStyle Libre) or from **xDrip+** running on the same phone,
and adds its own alarms, watch tile, widgets and an injection log. The interface is in Polish.

## Features

- **Glucose at a glance**: current reading with trend arrow, a history chart (6 / 12 / 24 h or a full day)
  with an adjustable green target range, a day summary (time in range, mean, lows)
  and a persistent notification with an optional mini chart.
- **Alarms**: low, high and missing-data alarms on the phone and the watch, with night mode, snooze
  and automatic muting while the worn watch confirms that it has vibrated for the alarm.
  An urgent low alarm (below 54 mg/dL by default) breaks the snooze and repeats until the glucose rises.
  An optional forecast warns when the current trend reaches the low threshold within 20 minutes.
- **Reminders**: basal insulin not logged by a chosen time, and the end of the xDrip+ sensor.
- **Wear OS**: glucose tile, complications and vibration alerts, kept in sync over the Wearable Data Layer.
- **Injection log**: bolus and basal injections with a carb-based bolus hint, scroll wheels for the
  multiplier and insulin units, an automatic meal cycle and today's suggested injection site.
- **Local history**: readings and injections stay on the phone; CSV export is available on demand.
- **Automatic export** (Settings → Data export): pick a file once, for example on Google Drive, and the app overwrites it
  daily or weekly with a ZIP of glucose, injections and settings. A silent reminder appears when there was no export for
  7, 14 or 30 days. The same ZIP can be restored later; only missing readings and injections are added.
- **PDF report** (Settings → Data export): a LibreView-style report for any range of full days with selectable topics:
  AGP, monthly summary, daily log, snapshot, mealtime patterns, weekly summary, settings and device, daily trends.
  The time-in-range bounds default to 70–180 mg/dL and can be changed before generating;
  the consensus goals are printed only for that default range.
  The patient's name and birth date for its header are set in Profile.
- **xDrip+ sensor timer**: enter the sensor start date to see how much sensor life is left;
  the end can also be entered by hand.

## Build

Kotlin and Jetpack Compose; modules `app` (phone, minSdk 26), `wear` (Wear OS, minSdk 30) and `core` (shared logic).

```
./gradlew :app:assembleDebug :wear:assembleDebug
```

## Made with AI

This project is 100% generated with the help of AI: the code, tests and documentation were written by AI models
under the author's direction.

## Privacy

Login data is encrypted with the Android Keystore. Glucose and injection data are only shared with the
chosen data source and the paired watch, and written to the automatic export file if you set one up.
Android may also include the phone's history and settings, but not the login data, in your Google backup.
The watch app is excluded from backups.

MohgWatch is a personal project, not a medical device. Do not make treatment decisions based on it alone.

Wersja aplikacji: v4.0
