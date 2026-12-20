# ProGuard / R8 rules for Math Genius (Phase 1)
# Keep Room database and entities intact when minification is enabled.
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**
