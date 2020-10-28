package samuelpalmer.autorefreshrate;

import java.util.Comparator;

/**
 * Sorts refresh rates by how compatible they are with the given frame rate. More compatible refresh
 * rates will be considered "less" (aka earlier) than less compatible refresh rates.
 */
public class FrameRateToRefreshRateComparator implements Comparator<Float> {

    private final float frameRateFps;

    public FrameRateToRefreshRateComparator(float frameRateFps) {
        this.frameRateFps = frameRateFps;
    }

    @Override
    public int compare(Float refreshRateHz1, Float refreshRateHz2) {

        if (refreshRateHz1.equals(refreshRateHz2))
            return 0;

        if (refreshRateHz1.equals(frameRateFps))
            return -1;

        if (refreshRateHz2.equals(frameRateFps))
            return 1;

        // TODO: Implement this properly!

        float deviation1 = refreshRateHz1 % frameRateFps;
        float deviation2 = refreshRateHz2 % frameRateFps;
        return Float.compare(deviation1, deviation2);
    }

}
