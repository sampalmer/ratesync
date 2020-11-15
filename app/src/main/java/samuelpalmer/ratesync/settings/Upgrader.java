package samuelpalmer.ratesync.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import android.util.SparseArray;

import samuelpalmer.ratesync.BuildConfig;
import samuelpalmer.ratesync.CurrentProcess;
import samuelpalmer.ratesync.processes.service.ServiceSettings;
import samuelpalmer.ratesync.processes.ui.ApplicationSettings;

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
        SharedPreferences prefs = getPrefsForProcess(context);

        int settingsVersion = prefs.getInt(getSettingsVersionKey(context), 0);
        if (settingsVersion == BuildConfig.VERSION_CODE) {
            Log.d(TAG, "No upgrade needed");
            // App version hasn't changed, so we won't do anything
            return;
        }

        if (settingsVersion == 0) {
            // This is the first time the app has started up, so we'll record the current version
            // for use when the app is upgraded in the future
            Log.i(TAG, "App started for first time. Recording app version.");
        } else {
            if (settingsVersion > BuildConfig.VERSION_CODE) {
                // The app has been downgraded. We don't know the settings format for the future
                // version of the app, so we'll have to start from scratch.
                Log.i(TAG, String.format("App downgraded from version %d to version %d. Clearing settings.", settingsVersion, BuildConfig.VERSION_CODE));
                prefs.edit().clear().apply();
            } else {
                // The app has been upgraded, so we'll run the upgrade script for each version
                // between the old version and the new version
                Log.i(TAG, String.format("Upgrading from version %d to version %d", settingsVersion, BuildConfig.VERSION_CODE));
                runMigrations(context, prefs, settingsVersion + 1, BuildConfig.VERSION_CODE);
            }
        }

        prefs
                .edit()
                .putInt(getSettingsVersionKey(context), BuildConfig.VERSION_CODE)
                .apply();
    }

    private static String getSettingsVersionKey(Context context) {
        if (CurrentProcess.isServiceProcess(context))
            return ServiceSettings.KEY_APP_VERSION;
        else
            return ApplicationSettings.KEY_APP_VERSION;
    }

    private static SharedPreferences getPrefsForProcess(Context context) {
        if (CurrentProcess.isServiceProcess(context))
            return ServiceSettings.getSharedPreferences(context);
        else
            return ApplicationSettings.getSharedPreferences(context);
    }

    private static void runMigrations(Context context, SharedPreferences prefs, int fromVersion, @SuppressWarnings("SameParameterValue") int toVersion) {
        SparseArray<Migration> migrations = Migrations.buildMap();

        for (int version = fromVersion; version <= toVersion; ++version) {
            Migration migration = migrations.get(version);
            if (migration != null) {
                Log.i(TAG, "Running upgrade script for version " + version);

                SharedPreferences.Editor editor = prefs.edit();

                if (CurrentProcess.isServiceProcess(context))
                    migration.upgradeServiceProcessData(context, prefs, editor);
                else
                    migration.upgradeUiProcessData(context, prefs, editor);

                // Keeping the settings version in sync with the upgrade scripts in case the app crashes or is killed part-way through.
                editor.putInt(getSettingsVersionKey(context), version);
                editor.apply();
            }
        }
    }

    private Upgrader() {}

}
