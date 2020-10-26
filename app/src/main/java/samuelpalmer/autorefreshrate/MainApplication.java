package samuelpalmer.autorefreshrate;

import android.app.Application;
import android.util.Log;

public class MainApplication extends Application {

    private static final String TAG = MainApplication.class.getSimpleName();

    @Override
    public void onCreate() {
        super.onCreate();

        Log.i(TAG, "Process created");

        Notifications.createServiceChannel(this);
    }

}
