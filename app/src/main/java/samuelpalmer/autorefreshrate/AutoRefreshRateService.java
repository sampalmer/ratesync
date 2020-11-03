package samuelpalmer.autorefreshrate;

import android.app.Notification;
import android.app.Service;
import android.content.Intent;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.os.HandlerCompat;

import samuelpalmer.autorefreshrate.utilities.eventhandling.EventHandler;

/**
 * Keeps the app process alive and coordinates background logic
 */
public class AutoRefreshRateService extends Service {

    private static final String TAG = AutoRefreshRateService.class.getSimpleName();

    private static final int PAUSE_ATTEMPT_INTERVAL_MILLIS = 500;
    private static final int PAUSE_HOLD_TIME_MILLIS = 500;
    private static final int KEY_PRESS_DELAY_MILLIS = 500;

    private FrameRateMonitor frameRateMonitor;
    private RefreshRateUpdater refreshRateUpdater;
    private PlaybackMonitor playbackMonitor;
    private Handler handler;
    private KeyEventListener keyEventListener;

    private Float frameRate;
    private MediaController currentSession;
    private State state;

    private enum State {
        WAITING_FOR_SESSION,
        WAITING_FOR_PLAYBACK,
        WAITING_FOR_PAUSE,
        WAITING_FOR_PAUSE_POSTPONED,
        HOLDING_PAUSE,
        PAUSE_HOLD_COMPLETE,
        RESUMING,
        REFRESH_RATE_SET,
    }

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
        handler = HandlerCompat.createAsync(getMainLooper());
        keyEventListener = new KeyEventListener(this);

        frameRateMonitor.subscribe(gotFrameRate);
        refreshRateUpdater.ensureStarted();
        playbackMonitor.subscribe(mediaSessionChanged);
        keyEventListener.subscribe(onKeyPress);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.i(TAG, "Destroyed");

        resetSession();

        keyEventListener.unsubscribe(onKeyPress);
        playbackMonitor.unsubscribe(mediaSessionChanged);
        refreshRateUpdater.ensureStopped();
        frameRateMonitor.unsubscribe(gotFrameRate);

        keyEventListener = null;
        handler = null;
        playbackMonitor = null;
        refreshRateUpdater = null;
        frameRateMonitor = null;

        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
    }

    private final EventHandler onKeyPress = new EventHandler() {

        @Override
        public void update() {
            if (state != State.WAITING_FOR_PAUSE)
                return;

            Log.i(TAG, "Got key press. Postponing pause attempts.");
            state = State.WAITING_FOR_PAUSE_POSTPONED;
            handler.removeCallbacks(attemptPause);
            handler.removeCallbacks(resumeWaitingForPause);
            handler.postDelayed(resumeWaitingForPause, KEY_PRESS_DELAY_MILLIS);
        }

    };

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
                state = State.WAITING_FOR_PLAYBACK;
                newSession.registerCallback(sessionStateChanged);

                PlaybackState playbackState = newSession.getPlaybackState();
                handlePlaybackState(playbackState);
            }
        }
    };

    private void resetSession() {
        state = State.WAITING_FOR_SESSION;
        frameRate = null;

        handler.removeCallbacks(resumeWaitingForPause);
        handler.removeCallbacks(attemptPause);
        handler.removeCallbacks(pauseHoldComplete);

        if (currentSession != null) {
            currentSession.unregisterCallback(sessionStateChanged);
            currentSession = null;
        }

        refreshRateUpdater.updateRefreshRateForFrameRate(null);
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

    private final MediaController.Callback sessionStateChanged = new MediaController.Callback() {

        @Override
        public void onPlaybackStateChanged(@Nullable PlaybackState playbackState) {
            super.onPlaybackStateChanged(playbackState);

            if (playbackState == null) {
                Log.w(TAG, "Playback state changed to null. Ignoring.");
                return;
            }

            handlePlaybackState(playbackState);
        }

    };

    private void handlePlaybackState(@NonNull PlaybackState playbackState) {
        if (state == State.WAITING_FOR_PLAYBACK && playbackState.getState() == PlaybackState.STATE_PLAYING) {
            Log.i(TAG, "Video is playing. Attempting to pause to work out whether it's a preview.");
            state = State.WAITING_FOR_PAUSE;
            attemptPause.run();
        } else if (state == State.WAITING_FOR_PAUSE && playbackState.getState() == PlaybackState.STATE_PAUSED) {
            Log.i(TAG, "Successfully paused without a corresponding key-press. Waiting to confirm this isn't a preview transitioning into stopped state.");
            handler.removeCallbacks(attemptPause);
            state = State.HOLDING_PAUSE;
            handler.postDelayed(pauseHoldComplete, PAUSE_HOLD_TIME_MILLIS);
        } else if (state == State.HOLDING_PAUSE && playbackState.getState() == PlaybackState.STATE_STOPPED) {
            Log.i(TAG, "Got stop event. Maybe the pause was triggered by a preview completing. Waiting for playback before we try again.");
            handler.removeCallbacks(pauseHoldComplete);
            state = State.WAITING_FOR_PLAYBACK;
        } else if (state == State.RESUMING) {
            checkIfResumingComplete(playbackState);
        }
    }

    private final Runnable attemptPause = new Runnable() {
        @Override
        public void run() {
            if (state != State.WAITING_FOR_PAUSE) {
                Log.w(TAG, "Got pause attempt callback when not waiting for pause");
                return;
            }

            Log.v(TAG, "Attempting pause");
            currentSession.getTransportControls().pause();
            handler.postDelayed(attemptPause, PAUSE_ATTEMPT_INTERVAL_MILLIS);
        }
    };

    private final Runnable resumeWaitingForPause = new Runnable() {
        @Override
        public void run() {
            if (state != State.WAITING_FOR_PAUSE_POSTPONED) {
                Log.w(TAG, "Got resume pause attempts callback when not postponing pause attempts");
                return;
            }

            PlaybackState playbackState = currentSession.getPlaybackState();
            if (playbackState.getState() == PlaybackState.STATE_PAUSED) {
                Log.i(TAG, "Waiting for playback before resuming pause attempts");
                state = State.WAITING_FOR_PLAYBACK;
            } else {
                Log.i(TAG, "Resuming pause attempts");
                state = State.WAITING_FOR_PAUSE;
            }

            attemptPause.run();
        }
    };

    private final Runnable pauseHoldComplete = new Runnable() {
        @Override
        public void run() {
            if (state != State.HOLDING_PAUSE) {
                Log.w(TAG, "Got pause hold complete callback while not holding pause. Ignoring.");
                return;
            }

            Log.i(TAG, "Pause held for " + PAUSE_HOLD_TIME_MILLIS + "ms. Playback is not a preview.");
            state = State.PAUSE_HOLD_COMPLETE;
            somethingChanged();
        }
    };

    private void somethingChanged() {
        if (frameRate != null && state == State.PAUSE_HOLD_COMPLETE) {
            // Netflix sometimes exist the video if we switch mode while paused, so we need to either resume or restart the session altogether
            Log.i(TAG, "We know the frame rate and are not in a preview. Resuming playback.");
            state = State.RESUMING;

            PlaybackState playbackState = currentSession.getPlaybackState();

            // Only sending the play command when necessary since it can have side effects such as opening the selected item in Netflix
            if (playbackState.getState() == PlaybackState.STATE_PAUSED)
                currentSession.getTransportControls().play();

            // Sometimes Netflix resumes playback after we pause it, so we might already be resumed
            checkIfResumingComplete(playbackState);
        } else if (frameRate != null && state != State.PAUSE_HOLD_COMPLETE) {
            Log.i(TAG, "Got the frame rate but don't know whether we're in a preview. Waiting to find out.");
        } else if (frameRate == null && state == State.PAUSE_HOLD_COMPLETE) {
            Log.i(TAG, "We know we're not in a preview but don't know the frame rate. Waiting to find out.");
        } else {
            Log.w(TAG, "Don't know frame rate or whether we're in a preview. We shouldn't have got here.");
        }
    }

    private void checkIfResumingComplete(PlaybackState playbackState) {
        if (state != State.RESUMING)
            throw new IllegalStateException("In state " + state.name());

        if (playbackState.getState() == PlaybackState.STATE_PLAYING) {
            Log.i(TAG, "Playback resumed. Switching refresh rate.");
            refreshRateUpdater.updateRefreshRateForFrameRate(frameRate);
            state = State.REFRESH_RATE_SET;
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
