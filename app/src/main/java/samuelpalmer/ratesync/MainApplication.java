package samuelpalmer.ratesync;

import android.app.Application;
import android.util.Log;

import samuelpalmer.ratesync.settings.Upgrader;

public class MainApplication extends Application {

    private static final String TAG = MainApplication.class.getSimpleName();

    private SettingsServiceSync settingsServiceSync;
    private AppDisabler appDisabler;

    @Override
    public void onCreate() {
        super.onCreate();

        Log.i(TAG, "Process created");

        Upgrader.upgradeAppSettings(this);
        Notifications.createServiceChannel(this);

        // Our process is just starting up, so we'll ensure the service is running if needed in
        // case it was killed by a device restart, app upgrade, crash, or the user
        settingsServiceSync = new SettingsServiceSync(this);
        settingsServiceSync.ensureStarted();

        appDisabler = new AppDisabler(this);
        appDisabler.ensureStarted();
    }

    @Override
    public void onTerminate() {
        super.onTerminate();

        appDisabler.ensureStopped();
        appDisabler = null;

        settingsServiceSync.ensureStopped();
        settingsServiceSync = null;
    }

}
