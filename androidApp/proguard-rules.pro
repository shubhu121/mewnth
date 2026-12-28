# Room creates its generated databases by reflection. WorkManager, which Glance uses, has one.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
