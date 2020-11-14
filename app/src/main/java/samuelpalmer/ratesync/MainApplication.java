package samuelpalmer.ratesync;

import android.app.Application;
import android.util.Log;

import samuelpalmer.ratesync.settings.Upgrader;

public class MainApplication extends Application {

    private static final String TAG = MainApplication.class.getSimpleName();

    @Override
    public void onCreate() {
        super.onCreate();

        Log.i(TAG, "Process created");

        Upgrader.upgradeAppSettings(this);
        Notifications.createServiceChannel(this);
        ServiceController.ensureStarted(this);
    }

}
