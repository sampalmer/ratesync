package samuelpalmer.shieldsimulator;

import android.util.Log;

public class NvidiaShieldLogSimulator {

    public static void setStartVideoFrameRate(FrameRate frameRate) {
            Log.d("NvOsDebugPrintf", "NVMEDIA: FrameRate = " + frameRate.nvidiaLogStartUp);
    }

    private NvidiaShieldLogSimulator() {}

}
