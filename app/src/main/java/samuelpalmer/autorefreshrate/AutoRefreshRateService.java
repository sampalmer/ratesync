package samuelpalmer.autorefreshrate;

import android.app.Notification;
import android.app.Service;
import android.content.Intent;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;

import samuelpalmer.autorefreshrate.utilities.eventhandling.EventHandler;

/**
 * Keeps the app process alive and coordinates background logic
 */
public class AutoRefreshRateService extends Service {

    private static final String TAG = AutoRefreshRateService.class.getSimpleName();

    private FrameRateMonitor frameRateMonitor;
    private RefreshRateUpdater refreshRateUpdater;
    private PlaybackMonitor playbackMonitor;

    private Float frameRate;
    private MediaController currentSession;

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

        frameRateMonitor = new FrameRateMonitor(this);
        refreshRateUpdater = new RefreshRateUpdater(this);
        playbackMonitor = new PlaybackMonitor(this);

        frameRateMonitor.subscribe(gotFrameRate);
        refreshRateUpdater.ensureStarted();
        playbackMonitor.subscribe(mediaSessionChanged);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.i(TAG, "Destroyed");

        resetSession();

        playbackMonitor.unsubscribe(mediaSessionChanged);
        refreshRateUpdater.ensureStopped();
        frameRateMonitor.unsubscribe(gotFrameRate);

        playbackMonitor = null;
        refreshRateUpdater = null;
        frameRateMonitor = null;

        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
    }

    private final EventHandler mediaSessionChanged = new EventHandler() {
        @Override
        public void update() {
            MediaController newSession = playbackMonitor.getCurrentSession();

            if (newSession == null || currentSession != null) {
                Log.i(TAG, "Media session ended. Resetting.");
                resetSession();
            }

            if (newSession != null) {
                Log.i(TAG, "Media session started. Waiting for frame rate to arrive.");
                currentSession = newSession;
            }
        }
    };

    private void resetSession() {
        frameRate = null;

        if (currentSession != null) {
            currentSession.unregisterCallback(sessionStateChanged);
            currentSession = null;
        }

        refreshRateUpdater.updateRefreshRateForFrameRate(null); }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.i(TAG, "Start command received");
        return super.onStartCommand(intent, flags, startId);
    }

    private final EventHandler gotFrameRate = new EventHandler() {
        @Override
        public void update() {
            if (currentSession == null) {
                Log.w(TAG, "Got frame rate outside of media session. Ignoring.");
                return;
            }

            frameRate = frameRateMonitor.getFrameRate();

            Log.i(TAG, "Got frame rate " + frameRate + "  Hz for media session. Attempting to seek to work out if this is a preview...");
            currentSession.registerCallback(sessionStateChanged);
        }
    };

    private final MediaController.Callback sessionStateChanged = new MediaController.Callback() {

        @Override
        public void onPlaybackStateChanged(@Nullable PlaybackState playbackState) {
            super.onPlaybackStateChanged(playbackState);

            if (playbackState == null) {
                Log.w(TAG, "Playback state changed to null. Ignoring.");
                //noinspection UnnecessaryReturnStatement
                return;
            }
        }

    };

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }



}
