package samuelpalmer.autorefreshrate;

import org.junit.Test;

import static org.hamcrest.MatcherAssert.*;
import static org.hamcrest.Matchers.*;

public class FrameRateToRefreshRateComparatorTest {

    @Test
    public void treatsEqualRefreshRatesAsEqual() {
        // Using a frame rate that is very undesirable because it both drops frames and does so unevenly, in order to throw things off
        // Using non-integer refresh rates to further complicate things
        int result = compare(45.01f, 29.99f, 29.99f);
        assertThat(result, equalTo(0));
    }

    @Test
    public void prefersToAvoidDroppingFramesAtAllCosts() {
        // Using a very close refresh rate that will only drop a tiny amount of frames to make it a tempting choice
        // Using a far off refresh rate that won't drop any frames but has very bad uneven frame doubling to also make it a tough choice
        int result = compare(30, 29.95f, 45);
        assertThat(result, greaterThan(0));
    }

    @Test
    public void prefersTheLeastFrameDropsWhenNecessary() {
        int result = compare(60, 30, 29.97f);
        assertThat(result, lessThan(0));
    }

    @Test
    public void prefersEvenFrameDoubling() {
        int result = compare(30, 59.94f, 60);
        assertThat(result, greaterThan(0));

        int result2 = compare(29.97f, 59.94f, 60);
        assertThat(result2, lessThan(0));
    }

    @Test
    public void prefersLowerRefreshRate() {
        int result = compare(30, 30, 60);
        assertThat(result, lessThan(0));
    }

    private static int compare(float frameRateFps, float refreshRateHz1, float refreshRateHz2) {
        FrameRateToRefreshRateComparator comparator = new FrameRateToRefreshRateComparator(frameRateFps);
        return comparator.compare(refreshRateHz1, refreshRateHz2);
    }

}
