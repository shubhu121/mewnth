# Room creates its generated databases by reflection. WorkManager, which Glance uses, has one.
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# Glance finds a widget's copies on the home screen by its class. The three classes differ only in a constructor argument,
# so the shrinker would merge them into one, and a refresh would then draw every widget as the same kind.
-keep class * extends androidx.glance.appwidget.GlanceAppWidget
