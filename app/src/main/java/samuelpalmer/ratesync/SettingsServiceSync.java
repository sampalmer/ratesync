package samuelpalmer.ratesync;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.core.content.ContextCompat;

import samuelpalmer.ratesync.settings.AppSettingMonitor;
import samuelpalmer.ratesync.settings.ApplicationSettings;
import samuelpalmer.ratesync.utilities.State;
import samuelpalmer.ratesync.utilities.eventhandling.EventHandler;

/**
 * Synchronises the {@link samuelpalmer.ratesync.settings.ApplicationSettings#KEY_IS_ON} setting
 * to the service running state. This allows us to indirectly control the service running state
 * by changing the setting, while also keeping track of the user's preferred running state, even
 * across device restarts etc.
 */
public class SettingsServiceSync extends State {

    private static final String TAG = SettingsServiceSync.class.getSimpleName();

    private final AppSettingMonitor appSettingMonitor;
    private final Context context;

    public SettingsServiceSync(Context context) {
        appSettingMonitor = new AppSettingMonitor(context, ApplicationSettings.KEY_IS_ON);
        this.context = context;
    }

    @Override
    protected void start() {
        appSettingMonitor.subscribe(onStateChanged);
        Log.i(TAG, "Starting up. Syncing.");
        ServiceController.syncServiceState(context);
    }

    @Override
    protected void stop() {
        appSettingMonitor.unsubscribe(onStateChanged);
    }

    private final EventHandler onStateChanged = new EventHandler() {
        @Override
        public void update() {
            Log.i(TAG, "Service setting changed. Syncing.");
            ServiceController.syncServiceState(context);
        }
    };

}
