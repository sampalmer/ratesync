package samuelpalmer.ratesync.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import samuelpalmer.ratesync.BuildConfig;

/**
 * Handles differences in app setting structure across different versions of the app
 */
public class Upgrader {

    private static final String TAG = Upgrader.class.getSimpleName();

    /**
     * Updates app settings to the format and structure used in the current running version of the
     * app
     */
    public static void upgradeAppSettings(Context context) {
        SharedPreferences prefs = ApplicationSettings.getSharedPreferences(context);

        int settingsVersion = prefs.getInt(ApplicationSettings.KEY_APP_VERSION, 0);
        if (settingsVersion == BuildConfig.VERSION_CODE) {
            Log.d(TAG, "No upgrade needed");
            // App version hasn't changed, so we won't do anything
            return;
        }

        SharedPreferences.Editor editor = prefs.edit();
        if (settingsVersion == 0) {
            // This is the first time the app has started up, so we'll record the current version
            // for use when the app is upgraded in the future
            Log.i(TAG, "App started for first time. Recording app version.");
        } else {
            if (settingsVersion > BuildConfig.VERSION_CODE) {
                // The app has been downgraded. We don't know the settings format for the future
                // version of the app, so we'll have to start from scratch.
                Log.i(TAG, String.format("App downgraded from version %d to version %d. Clearing settings.", settingsVersion, BuildConfig.VERSION_CODE));
                editor.clear();
            } else {
                // The app has been upgraded, so we'll run the upgrade script for each version
                // between the old version and the new version
                Log.i(TAG, String.format("Upgrading from version %d to version %d", settingsVersion, BuildConfig.VERSION_CODE));
                for (int version = settingsVersion + 1; version <= BuildConfig.VERSION_CODE; ++version) {
                    //noinspection SwitchStatementWithTooFewBranches
                    switch (version) {
                        // Put upgrade logic here
                        default:
                            break;
                    }
                }
            }
        }

        editor
                .putInt(ApplicationSettings.KEY_APP_VERSION, BuildConfig.VERSION_CODE)
                .apply();
    }

    private Upgrader() {}

}
