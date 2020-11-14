package samuelpalmer.ratesync.ui;

import android.app.AppOpsManager;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;

import samuelpalmer.ratesync.BuildConfig;
import samuelpalmer.ratesync.NotificationListener;
import samuelpalmer.ratesync.R;
import samuelpalmer.ratesync.ServiceController;
import samuelpalmer.ratesync.ui.permissionwizard.PermissionWizardActivity;
import samuelpalmer.ratesync.utilities.AdbPermissionCheck;
import samuelpalmer.ratesync.utilities.AppOpMonitor;
import samuelpalmer.ratesync.utilities.DeveloperOptionsEnabledStateMonitor;
import samuelpalmer.ratesync.utilities.DeviceInfo;
import samuelpalmer.ratesync.utilities.NetworkDebuggingEnabledStateMonitor;
import samuelpalmer.ratesync.utilities.NotificationListenerEnabledStateMonitor;
import samuelpalmer.ratesync.utilities.eventhandling.EventHandler;

public class MainActivity extends FragmentActivity {

    private static final String FRAGMENT_DEVICE_UNSUPPORTED = "device_unsupported";

    private AppOpMonitor usageOpMonitor;
    private NotificationListenerEnabledStateMonitor notificationListenerEnabledStateMonitor;
    private AppOpMonitor displayOverOtherAppsMonitor;
    private DeveloperOptionsEnabledStateMonitor developerOptionsEnabledStateMonitor;
    private NetworkDebuggingEnabledStateMonitor networkDebuggingEnabledStateMonitor;
    private AdbPermissionCheck adbPermissionCheck;

    private TextView appStatusTextView;
    private View permissionsSection;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        usageOpMonitor = new AppOpMonitor(this, AppOpsManager.OPSTR_GET_USAGE_STATS);
        notificationListenerEnabledStateMonitor = new NotificationListenerEnabledStateMonitor(this, NotificationListener.class);
        displayOverOtherAppsMonitor = new AppOpMonitor(this, AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW);
        developerOptionsEnabledStateMonitor = new DeveloperOptionsEnabledStateMonitor(this);
        networkDebuggingEnabledStateMonitor = new NetworkDebuggingEnabledStateMonitor(this);
        adbPermissionCheck = new AdbPermissionCheck(this);
        adbPermissionCheck.onResult.subscribe(gotPermissionStatus);

        appStatusTextView = findViewById(R.id.app_status);
        permissionsSection = findViewById(R.id.app_permissions);
        Button allowPermissionsButton = findViewById(R.id.app_permissions_allow);

        String appName = getString(R.string.app_name);
        String appStatus = getString(R.string.app_status_on, appName);
        appStatusTextView.setText(appStatus);

        allowPermissionsButton.setOnClickListener((v) -> startActivity(new Intent(this, PermissionWizardActivity.class)));

        boolean isSupportedDevice = DeviceInfo.isNvidiaShieldTv() || BuildConfig.DEBUG && DeviceInfo.isEmulator();
        if (!isSupportedDevice) {
            FragmentManager fragmentManager = getSupportFragmentManager();
            Fragment existingFragment = fragmentManager.findFragmentByTag(FRAGMENT_DEVICE_UNSUPPORTED);

            if (existingFragment == null) {
                fragmentManager
                        .beginTransaction()
                        .add(android.R.id.content, new DeviceUnsupportedFragment(), FRAGMENT_DEVICE_UNSUPPORTED)
                        .commit();
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        adbPermissionCheck.onResult.unsubscribe(gotPermissionStatus);
        adbPermissionCheck = null;
        networkDebuggingEnabledStateMonitor = null;
        developerOptionsEnabledStateMonitor = null;
        displayOverOtherAppsMonitor = null;
        notificationListenerEnabledStateMonitor = null;
        usageOpMonitor = null;

        permissionsSection = null;
        appStatusTextView = null;
    }

    @Override
    protected void onStart() {
        super.onStart();
        ServiceController.ensureStarted(this);

        // Ideally, we would kick off the permission check every time the activity is resumed,
        // but the problem is this will cause ADB dialog spam since the dialog will take focus away
        // from our activity and then return it when the dialog is closed
        adbPermissionCheck.ensureStarted();
    }

    @Override
    protected void onStop() {
        super.onStop();
        adbPermissionCheck.ensureStopped();
    }

    private final EventHandler gotPermissionStatus = new EventHandler() {
        @Override
        public void update() {
            boolean hasAdbPermission = adbPermissionCheck.isPermanentlyAuthorised();
            adbPermissionCheck.ensureStopped();

            boolean hasAllPermissions =
                    usageOpMonitor.hasPermission()
                    && notificationListenerEnabledStateMonitor.isEnabled()
                    && displayOverOtherAppsMonitor.hasPermission()
                    && developerOptionsEnabledStateMonitor.isEnabled()
                    && networkDebuggingEnabledStateMonitor.isEnabled()
                    && hasAdbPermission;

            appStatusTextView.setVisibility(hasAllPermissions ? View.VISIBLE : View.GONE);
            permissionsSection.setVisibility(hasAllPermissions ? View.GONE : View.VISIBLE);
        }
    };

}
