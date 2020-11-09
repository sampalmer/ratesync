package samuelpalmer.ratesync;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

public class MainActivity extends Activity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        TextView appStatusTextView = findViewById(R.id.app_status);
        String appName = getString(R.string.app_name);
        String appStatus = getString(R.string.app_status_on, appName);
        appStatusTextView.setText(appStatus);
    }

    @Override
    protected void onStart() {
        super.onStart();
        ServiceController.ensureStarted(this);
    }

    private void requestUsageAccess() {
        startActivity(ActivityMonitor.makeAcquirePermissionIntent());
        String usageAccessMessage = getString(R.string.enableUsageAccess, getString(R.string.app_name));
        Toast.makeText(this, usageAccessMessage, Toast.LENGTH_LONG).show();
    }

    private void requestDisplayOverOtherApps() {
        startActivity(RefreshRateOverrider.makeAcquirePermissionIntent());
        String displayOverOtherAppsMessage = getString(R.string.enableDisplayOverOtherApps, getString(R.string.app_name));
        Toast.makeText(this, displayOverOtherAppsMessage, Toast.LENGTH_LONG).show();
    }

    private void requestNotificationAccess() {
        startActivity(NotificationListener.makeAcquirePermissionIntent());
        String notificationAccessMessage = getString(R.string.enableNotificationAccess, getString(R.string.app_name));
        Toast.makeText(this, notificationAccessMessage, Toast.LENGTH_LONG).show();
    }

}
