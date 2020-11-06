package samuelpalmer.autorefreshrate;

import android.app.Activity;
import android.os.Bundle;

import androidx.annotation.Nullable;

import samuelpalmer.autorefreshrate.utilities.eventhandling.EventRegistrar;
import samuelpalmer.autorefreshrate.utilities.eventhandling.UpdatingEventRegistrar;

public class RefreshRateSwitcherActivity extends Activity {

    public static boolean isShowing = false;
    public static final UpdatingEventRegistrar onShowingChanged = new UpdatingEventRegistrar();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void onStart() {
        super.onStart();
    }

    @Override
    protected void onStop() {
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        isShowing = true;
        onShowingChanged.report();
    }

    @Override
    protected void onPause() {
        super.onPause();
        isShowing = false;
        onShowingChanged.report();
    }

}
