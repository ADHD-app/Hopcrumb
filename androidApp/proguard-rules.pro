# App-level R8 rules. Libraries ship their own consumer rules.

# WorkManager's database (androidx.work.impl.WorkDatabase_Impl), via com.google.android.play:asset-delivery (Play AI
# packs). Room 2.x creates it reflectively with the no-arg constructor, but room-runtime 2.5.0's consumer rule keeps
# only the class; R8 full mode (AGP 9 default) then drops the constructor and the app crashes at start in
# WorkManagerInitializer ("Failed to create an instance of class androidx.work.impl.WorkDatabase"). Room 3 ships the
# equivalent rule with <init>() itself.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
