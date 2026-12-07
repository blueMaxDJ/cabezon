# Caltrain

The next two Caltrain departures from whichever of San Francisco (4th & King) or Redwood City you are closer to.

From San Francisco those are the next two trains toward Redwood City. From Redwood City they are the next two trains toward San Francisco. Times are in Pacific time, including weekends, holidays, and trips that run past midnight.

## Using it

Open the app for the same two trains on a full screen. One of the ways to use it is a home-screen widget: long-press the home screen, choose Widgets, and add **Next two trains**. The app can pin that widget for you. Allow location, including all-the-time access, so the widget can switch stations while the app is closed.

The widget is a short board. The route reads **SF → RWC** or **RWC → SF**, and each train is one line with the departure, the arrival, how soon it leaves, and the train number.

## Live times

Departure and arrival times come from Caltrain's station predictions:

- [San Francisco](https://www.caltrain.com/gtfs/stops/san_francisco/predictions)
- [Redwood City](https://www.caltrain.com/gtfs/stops/redwood_city/predictions)

The header says **Live** when a train is using a prediction. If a train is missing from that feed, the time comes from the timetable instead. The widget marks that row **Sch**, and the app marks it **Scheduled**.

The timetable is the [Caltrain GTFS feed](https://data.trilliumtransit.com/gtfs/caltrain-ca-us/caltrain-ca-us.zip). A copy is bundled in the app, and the app downloads a fresh copy about once a day.

While a train is coming up, the widget refreshes about once a minute. Opening the app also refreshes it.

## Build

Android 12 or newer (minSdk 31), JDK 17, and the Android SDK.

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`.
