# Keep Room entities & WorkManager workers
-keep class com.umd.app.data.local.** { *; }
-keep class com.umd.app.data.worker.DownloadWorker { *; }

# Keep OkHttp optional platform warnings quiet
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
