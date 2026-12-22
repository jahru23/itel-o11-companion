# Android components referenced by the manifest / system reflection
-keep public class id.o11.companion.O11Application { *; }
-keep public class id.o11.companion.MainActivity { *; }
-keep public class id.o11.companion.service.DeviceForegroundService { *; }
-keep public class id.o11.companion.notification.WatchNotificationListener { *; }
-keep public class id.o11.companion.companion.WatchCompanionService { *; }
-keep public class id.o11.companion.sync.HealthSyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
