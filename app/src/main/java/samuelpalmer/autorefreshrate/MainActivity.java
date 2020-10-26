package samuelpalmer.autorefreshrate;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;

import androidx.core.content.ContextCompat;

public class MainActivity extends Activity {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Button startButton = findViewById(R.id.button_start);
        Button stopButton = findViewById(R.id.button_stop);

        Intent service = new Intent(this, AutoRefreshRateService.class);

        startButton.setOnClickListener(v -> ContextCompat.startForegroundService(this, service));
        stopButton.setOnClickListener(v -> stopService(service));
    }

}
