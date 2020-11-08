package samuelpalmer.ratesync;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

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

}
