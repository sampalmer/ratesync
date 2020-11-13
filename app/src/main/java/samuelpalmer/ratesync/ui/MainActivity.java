package samuelpalmer.ratesync.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;

import samuelpalmer.ratesync.BuildConfig;
import samuelpalmer.ratesync.R;
import samuelpalmer.ratesync.ServiceController;
import samuelpalmer.ratesync.ui.permissionwizard.PermissionWizardActivity;
import samuelpalmer.ratesync.utilities.DeviceInfo;

public class MainActivity extends FragmentActivity {

    private static final String FRAGMENT_DEVICE_UNSUPPORTED = "device_unsupported";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        TextView appStatusTextView = findViewById(R.id.app_status);
        String appName = getString(R.string.app_name);
        String appStatus = getString(R.string.app_status_on, appName);
        appStatusTextView.setText(appStatus);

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
        } else {
            startActivity(new Intent(this, PermissionWizardActivity.class));
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        ServiceController.ensureStarted(this);
    }

}
