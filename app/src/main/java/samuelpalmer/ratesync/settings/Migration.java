package samuelpalmer.ratesync.settings;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * A single upgrade script for a particular version of the app
 */
@SuppressWarnings("EmptyMethod")
class Migration {

    /**
     * Upgrades the UI process's data. This is called from within the UI process, so it must not access the service process's data.
     */
    public void upgradeUiProcessData(Context context, SharedPreferences applicationSettings, SharedPreferences.Editor editor) {}

    /**
     * Upgrades the service process's data. This is called from within the service process, so it must not access the UI process's data.
     */
    public void upgradeServiceProcessData(Context context, SharedPreferences serviceSettings, SharedPreferences.Editor editor) {}

}
