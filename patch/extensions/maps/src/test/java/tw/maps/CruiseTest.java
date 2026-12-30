package tw.maps;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;
import java.util.Random;

public class CruiseTest {
    /** A real row, heading for Taipei. */
    private static final String ROW = "國道五號,,國道五號北向34.9公里,國道公路警察局,第九公路警察大隊,121.78095,24.791565,往北,90\r\n";
    private static final double LAT = 24.791565, LNG = 121.78095;

    private final Cruise cruise = new Cruise();
    private final CameraAhead ahead = new CameraAhead();
    private final SpeedCameraData data = SpeedCameraDataTest.parse(ROW);
    private long now = 1_000_000;
    private int passed, shown, first = -1, last = Integer.MAX_VALUE;

    /** One second further: [y] m north and [x] m east of the camera. */
    private List<CameraAhead.Item> at(double x, double y, double kmh, double heading) {
        List<CameraAhead.Item> items = cruise.update(data, null, LAT + y / 110750, LNG + x / (111320 * Math.cos(Math.toRadians(LAT))), kmh / 3.6, heading, now);
        ahead.update(items, cruise.driven, kmh / 3.6);
        now += 1000;
        if (ahead.passed) passed++;
        if (ahead.next != null) {
            shown++;
            if (first < 0) first = ahead.distance;
            last = ahead.distance;
        }
        return items;
    }

    private void north(double from, double to, double aside, double kmh, Random noise) {
        for (double y = -from; y <= to; y += kmh / 3.6) {
            at(aside + (noise == null ? 0 : noise.nextGaussian() * 4), y + (noise == null ? 0 : noise.nextGaussian() * 4), kmh, noise == null ? 0 : (noise.nextGaussian() * 3 + 360) % 360);
        }
    }

    @Test public void countsDownAndPassesOnce() {
        north(1500, 400, 12, 90, null);
        assertEquals(1, passed);
        assertEquals(500, first, 60);
        assertTrue("last " + last, last < 30);
        assertNull(ahead.next);
        assertEquals(-1, ahead.limit);
    }

    @Test public void withTheErrorsOfGpsAsWell() {
        for (int seed = 0; seed < 40; seed++) {
            cruise.clear();
            ahead.clear();
            passed = 0;
            now += 60_000;
            north(1500, 400, 12, 70, new Random(seed));
            assertEquals("seed " + seed, 1, passed);
        }
    }

    @Test public void theLimitIsThatOfTheCamera() {
        north(200, -100, 0, 60, null);
        assertEquals(90, ahead.limit);
        assertTrue(ahead.announced);
    }

    @Test public void notForTheOtherDirectionNorAnotherRoad() {
        for (double y = 1000; y > -300; y -= 20) at(0, y, 72, 180);
        cruise.clear();
        north(1000, 300, 90, 72, null);
        cruise.clear();
        // Crossing the road it stands on, some way before it.
        for (double x = -600; x < 600; x += 15) at(x, -150, 54, 90);
        assertEquals(0, shown);
    }

    @Test public void turningOffBeforeItIsNoPassing() {
        north(400, -45, 0, 50, null);
        assertTrue(shown > 0);
        for (double x = 10; x < 400; x += 14) at(x, -45, 50, 90);
        assertEquals(0, passed);
        assertNull(ahead.next);
    }

    @Test public void standingStillItStays() {
        north(400, -150, 0, 50, null);
        int before = ahead.distance;
        for (int i = 0; i < 90; i++) at(0, -150, 0, Double.NaN);
        assertEquals(before, ahead.distance, 15);
        assertTrue(ahead.next != null);
    }

    @Test public void aGapBeginsAnew() {
        north(400, -200, 0, 50, null);
        now += 60_000;
        assertTrue(at(0, -200, 50, 0).isEmpty());
        assertFalse(at(0, -186, 50, 0).isEmpty());
    }

    @Test public void nothingWithoutListsOrDirection() {
        assertTrue(cruise.update(null, null, LAT, LNG, 10, 0, now).isEmpty());
        cruise.clear();
        assertTrue(cruise.update(data, null, LAT - 0.001, LNG, 10, Double.NaN, now + 1000).isEmpty());
    }
}
