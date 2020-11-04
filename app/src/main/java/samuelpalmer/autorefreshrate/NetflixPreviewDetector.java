package samuelpalmer.autorefreshrate;

import android.content.Context;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.os.HandlerCompat;

import samuelpalmer.autorefreshrate.utilities.eventhandling.EventHandler;
import samuelpalmer.autorefreshrate.utilities.eventhandling.EventRegistrarAdaptor;

public class NetflixPreviewDetector extends EventRegistrarAdaptor {

    private static final String TAG = NetflixPreviewDetector.class.getSimpleName();

    /** How long to wait between pause attempts, in milliseconds */
    private static final int PAUSE_ATTEMPT_INTERVAL_MILLIS = 500;

    /** How long the video must stay in paused state for us to confirm it's not just transitioning into stopped state */
    private static final int PAUSE_HOLD_TIME_MILLIS = 500;

    /** How long postpone pause attempts after the user presses a key, in milliseconds */
    private static final int KEY_PRESS_DELAY_MILLIS = 500;

    private final MediaController mediaSession;
    private final Handler handler;
    private final KeyEventListener keyEventListener;

    private State state;
    private boolean isPossiblyPreview;

    private enum State {
        /** Video is not playing, so are waiting for it to start so we can check whether we can pause it */
        WAITING_FOR_PLAYBACK,

        /** Video is playing, and we are actively attempting to pause it to see if it responds */
        WAITING_FOR_PAUSE,

        /** Video is playing, but we are not attempting to pause it because the user recently pressed a button so may have interacted with it */
        WAITING_FOR_PAUSE_POSTPONED,

        /** Video appears to have been paused by us, so we are waiting to confirm it isn't just transitioning into stopped state */
        HOLDING_PAUSE,

        /** We have successfully paused the video and are now attempting to resume it */
        RESUMING,

        /** We have switched the refresh rate and no longer need to do anything */
        REFRESH_RATE_SET,
    }

    public NetflixPreviewDetector(Context context, MediaController mediaSession) {
        this.mediaSession = mediaSession;
        handler = HandlerCompat.createAsync(Looper.getMainLooper());
        keyEventListener = new KeyEventListener(context);
    }

    /** Returns <c>true</c> if the media session is playing a preview or if we are still working it out, or otherwise <c>false</c> */
    public boolean isPossiblyPreview() {
        if (!hasSubscriptions())
            throw new IllegalStateException("No subscribed");

        return isPossiblyPreview;
    }

    @Override
    protected void subscribeToAdaptee() {
        isPossiblyPreview = true;
        keyEventListener.subscribe(onKeyPress);
        mediaSession.registerCallback(sessionStateChanged, handler);

        PlaybackState playbackState = mediaSession.getPlaybackState();
        handlePlaybackState(playbackState);
    }

    @Override
    protected void unsubscribeFromAdaptee() {
        handler.removeCallbacks(resumeWaitingForPause);
        handler.removeCallbacks(attemptPause);
        handler.removeCallbacks(pauseHoldComplete);

        mediaSession.unregisterCallback(sessionStateChanged);
        keyEventListener.unsubscribe(onKeyPress);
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

    private void handlePlaybackState(PlaybackState playbackState) {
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
            mediaSession.getTransportControls().pause();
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

            PlaybackState playbackState = mediaSession.getPlaybackState();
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

            Log.i(TAG, "Pause held for " + PAUSE_HOLD_TIME_MILLIS + "ms. Playback is not a preview. Resuming playback.");
            // Netflix sometimes exits the video if we switch mode while paused, so we need to either resume or restart the session altogether
            state = State.RESUMING;

            PlaybackState playbackState = mediaSession.getPlaybackState();

            // Only sending the play command when necessary since it can have side effects such as opening the selected item in Netflix
            if (playbackState.getState() == PlaybackState.STATE_PAUSED)
                mediaSession.getTransportControls().play();

            // Sometimes Netflix resumes playback after we pause it, so we might already be resumed
            checkIfResumingComplete(playbackState);
        }
    };

    private void checkIfResumingComplete(PlaybackState playbackState) {
        if (state != State.RESUMING)
            throw new IllegalStateException("In state " + state.name());

        if (playbackState.getState() == PlaybackState.STATE_PLAYING) {
            Log.i(TAG, "Playback resumed. Finished detecting normal playback.");
            isPossiblyPreview = false;
            state = State.REFRESH_RATE_SET;
            report();
        }
    }

}
