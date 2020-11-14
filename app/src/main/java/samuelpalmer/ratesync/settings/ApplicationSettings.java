package samuelpalmer.ratesync.settings;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * The app's main {@link SharedPreferences} file. This is intentionally kept simple so that
 * {@link SharedPreferences} access is consistent with other apps.
 */
public abstract class ApplicationSettings {

    public static SharedPreferences getSharedPreferences(Context context) {
        return context.getSharedPreferences(getSharedPreferencesName(context), Context.MODE_PRIVATE);
    }

    public static String getSharedPreferencesName(Context context) {
        return context.getPackageName() + "_preferences";
    }

    /*
     * NOTE: If you change preference config, then add a migration to the "Migrations" class
     */

    /** Used for upgrading settings data when upgrading to a newer version of the app */
    public static final String KEY_APP_VERSION = "appVersion";

    /**
     * Whether the app is in "on" state. This setting is the source of truth about what the target
     * service state is.
     */
    public static final String KEY_ENABLED = "isEnabled";

}
