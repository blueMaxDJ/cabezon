# Caltrain

A home-screen widget for the next Caltrain in each direction between San Francisco (4th & King) and Redwood City.

The widget shows one southbound train and one northbound train that have not left yet and that stop at both stations. Times are in Pacific time, including weekends, holidays, and trips that run past midnight.

## Live times

Departure and arrival times come from Caltrain's station predictions:

- [San Francisco](https://www.caltrain.com/gtfs/stops/san_francisco/predictions)
- [Redwood City](https://www.caltrain.com/gtfs/stops/redwood_city/predictions)

When a train is missing from that feed, the widget falls back to the published timetable and marks the row **Scheduled**. The header says **Live** when either direction is using a prediction.

The timetable is the [Caltrain GTFS feed](https://data.trilliumtransit.com/gtfs/caltrain-ca-us/caltrain-ca-us.zip). A copy is bundled in the app, and the app downloads a fresh copy about once a day.

While a train is coming up, the widget refreshes about once a minute. Opening the app also refreshes it.

## Build

Android 12 or newer (minSdk 31), JDK 17, and the Android SDK.

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`. Install it, then add the **SF ↔ Redwood City** widget from the home-screen picker. The app can also pin the widget.
