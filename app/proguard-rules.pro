# NudgePal ProGuard / R8 rules

# Keep Room entities & DAOs intact for reflection/migration safety
-keep class com.nudgepal.app.data.entity.** { *; }
-keep interface com.nudgepal.app.data.dao.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }

# Keep WorkManager workers instantiated by class name
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Preserve line numbers for clean crash stack traces
-keepattributes SourceFile,LineNumberTable
