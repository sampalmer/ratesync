package samuelpalmer.autorefreshrate;

import android.app.Notification;
import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;

/**
 * Keeps the app process alive and coordinates background logic
 */
public class AutoRefreshRateService extends Service {

    private static final String TAG = AutoRefreshRateService.class.getSimpleName();
    private FrameRateMonitor frameRateMonitor;

    @Override
    public void onCreate() {
        super.onCreate();

        Log.i(TAG, "Created");

        // Starting foreground mode to ensure the app process is not killed by the OS
        Notification serviceNotification = new NotificationCompat.Builder(this, Notifications.CHANNEL_SERVICE)
                .setContentTitle(getText(R.string.app_name))
                .setSmallIcon(R.drawable.ic_notification)
                .build();

        startForeground(Notifications.ID_SERVICE, serviceNotification);

        frameRateMonitor = new FrameRateMonitor(this, frameRateFps -> Log.i(TAG, "Frame rate received: " + frameRateFps + " FPS"));
        frameRateMonitor.start();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.i(TAG, "Destroyed");

        frameRateMonitor.stop();

        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.i(TAG, "Start command received");
        return super.onStartCommand(intent, flags, startId);
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

}
