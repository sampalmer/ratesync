package samuelpalmer.ratesync;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import androidx.annotation.Nullable;

import samuelpalmer.ratesync.permissionwizard.PermissionWizardActivity;

public class MainActivity extends Activity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        TextView appStatusTextView = findViewById(R.id.app_status);
        String appName = getString(R.string.app_name);
        String appStatus = getString(R.string.app_status_on, appName);
        appStatusTextView.setText(appStatus);

        startActivity(new Intent(this, PermissionWizardActivity.class));
    }

    @Override
    protected void onStart() {
        super.onStart();
        ServiceController.ensureStarted(this);
    }

}
