package samuelpalmer.autorefreshrate;

import android.app.Notification;
import android.app.Service;
import android.content.Intent;
import android.media.session.MediaController;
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
    private RefreshRateOverrider refreshRateOverrider;
    private PlaybackMonitor playbackMonitor;

    private Float frameRate;
    private MediaController currentSession;
    private NetflixPreviewDetector previewDetector;
    private boolean isPossiblyPreview = true;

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
        refreshRateOverrider = new RefreshRateOverrider(this);
        playbackMonitor = new PlaybackMonitor(this);

        frameRateMonitor.subscribe(gotFrameRate);
        refreshRateOverrider.ensureStarted();
        playbackMonitor.subscribe(mediaSessionChanged);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.i(TAG, "Destroyed");

        resetSession();

        playbackMonitor.unsubscribe(mediaSessionChanged);
        refreshRateOverrider.ensureStopped();
        frameRateMonitor.unsubscribe(gotFrameRate);

        playbackMonitor = null;
        refreshRateOverrider = null;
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
                previewDetector = new NetflixPreviewDetector(AutoRefreshRateService.this, newSession);
                previewDetector.subscribe(previewStatusChanged);
                isPossiblyPreview = previewDetector.isPossiblyPreview();
            }
        }
    };

    private void resetSession() {
        frameRate = null;
        isPossiblyPreview = true;

        if (currentSession != null)
            currentSession = null;

        if (previewDetector != null) {
            previewDetector.unsubscribe(previewStatusChanged);
            previewDetector = null;
        }

        refreshRateOverrider.updateRefreshRateForFrameRate(null);
    }

    private final EventHandler gotFrameRate = new EventHandler() {
        @Override
        public void update() {
            if (currentSession == null) {
                Log.w(TAG, "Got frame rate outside of media session. Ignoring.");
                return;
            }

            float newFrameRate = frameRateMonitor.getFrameRate();
            if (frameRate != null) {
                Log.w(TAG, "Got frame rate " + newFrameRate + " FPS, but we already have frame rate " + frameRate + ". Ignoring.");
                return;
            }

            frameRate = newFrameRate;

            Log.i(TAG, "Got frame rate " + AutoRefreshRateService.this.frameRate + " Hz for media session");
            somethingChanged();
        }
    };

    private final EventHandler previewStatusChanged = new EventHandler() {
        @Override
        public void update() {
            if (!previewDetector.isPossiblyPreview()) {
                isPossiblyPreview = false;
                previewDetector.unsubscribe(previewStatusChanged);
                previewDetector = null;
                somethingChanged();
            }

            // We currently don't care if the media session turns back into a preview. That's not a supported scenario yet. :)
        }
    };

    private void somethingChanged() {
        if (frameRate != null && !isPossiblyPreview) {
            Log.i(TAG, "Got frame rate and normal playback. Switching refresh rate.");
            // TODO: Launch refresh rate switching activity, then wait for media session to go away, then switch refresh rate, then switch back, then resume playback
        }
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
