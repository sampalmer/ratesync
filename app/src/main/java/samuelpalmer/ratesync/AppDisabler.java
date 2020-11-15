package samuelpalmer.ratesync;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import samuelpalmer.ratesync.settings.ApplicationSettings;
import samuelpalmer.ratesync.utilities.State;
import samuelpalmer.ratesync.utilities.eventhandling.EventHandler;

/**
 * Disabled the app when a required permission is revoked. Note that permanent ADB authorisation is
 * not covered since that cannot be monitored.
 */
public class AppDisabler extends State {

    private static final String TAG = AppDisabler.class.getSimpleName();

    private final AllPermissionsMonitor allPermissionsMonitor;
    private final Context context;

    public AppDisabler(Context context) {
        allPermissionsMonitor = new AllPermissionsMonitor(context);
        this.context = context;
    }

    @Override
    protected void start() {
        allPermissionsMonitor.subscribe(allPermissionsChanged);
        check();
    }

    @Override
    protected void stop() {
        allPermissionsMonitor.unsubscribe(allPermissionsChanged);
    }

    private final EventHandler allPermissionsChanged = this::check;

    private void check() {
        boolean hasAllPermissions = allPermissionsMonitor.hasPermissions();
        if (!hasAllPermissions) {
            Log.w(TAG, "Not all permissions are granted. Disabling app.");
            ensureAppIsDisabled(context);
        }
    }

    /**
     * Disables the app if it is currently enabled
     */
    public static void ensureAppIsDisabled(Context context) {
        SharedPreferences prefs = ApplicationSettings.getSharedPreferences(context);

        boolean isEnabled = prefs.getBoolean(ApplicationSettings.KEY_ENABLED, false);
        if (!isEnabled) {
            // App is already disabled, so nothing to do
            return;
        }

        prefs
                .edit()
                .putBoolean(ApplicationSettings.KEY_ENABLED, false)
                .apply();
    }

}
