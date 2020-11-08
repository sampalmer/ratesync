package samuelpalmer.ratesync;

import android.content.Context;
import android.content.Intent;

import androidx.core.content.ContextCompat;

/**
 * Convenience class to start and stop the main service
 */
public class ServiceController {

    /**
     * Starts the service if it isn't already started
     */
    public static void ensureStarted(Context context) {
        Intent service = new Intent(context, AutoRefreshRateService.class);
        ContextCompat.startForegroundService(context, service);
    }

    private ServiceController() {}

}
