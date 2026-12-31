package tw.maps;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Against the very file that is patched into Maps. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class LargeRoadsTest {
    static LargeRoads roads;

    static LargeRoads load() throws Exception {
        for (String up : new String[] {"", "../", "../../", "../../../"}) {
            java.nio.file.Path file = Paths.get(up + "patches/src/main/resources/tw_large_motorcycle/roads.json");
            if (Files.exists(file)) return LargeRoads.read(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
        }
        throw new AssertionError("no roads.json");
    }

    @BeforeClass public static void read() throws Exception { roads = load(); }

    static LargeRoads.Stretch section(String id) {
        for (LargeRoads.Stretch s : roads.barred) if (s.id.equals(id)) return s;
        throw new AssertionError(id);
    }

    private static double[][] back(double[][] line) {
        double[][] out = new double[line.length][];
        for (int i = 0; i < line.length; i++) out[i] = line[line.length - 1 - i];
        return out;
    }

    private static double length(double[][] line) {
        double sum = 0;
        for (int i = 1; i < line.length; i++) sum += LargeRoads.metres(line[i - 1], line[i]);
        return sum;
    }

    @Test public void allSectionsAreThereInBothDirections() {
        double[] official = {1340, 5235, 6100, 4330, 2760, 2400};
        String[] numbers = {"65", "74", "76", "78", "82", "88"};
        for (int i = 0; i < 6; i++) for (int way = 1; way <= 2; way++) {
            LargeRoads.Stretch s = section("mr-" + numbers[i] + "-" + way);
            assertEquals("台" + numbers[i], s.road);
            assertFalse(s.whole);
            assertTrue(s.id + " " + length(s.line), length(s.line) > .6 * official[i] && length(s.line) < 1.7 * official[i]);
            assertTrue(s.id, s.past.length > 0);
            for (double[] p : s.past) assertTrue(s.id, near(p, s.line) < 3000);
        }
        int freeways = 0;
        for (LargeRoads.Stretch s : roads.barred) {
            if (s.whole) freeways++;
            // The one freeway where they may go, by the announcement of its first kilometres.
            assertFalse(s.road.equals("國道3甲"));
            assertTrue(s.road, !s.whole || s.road.matches("國道[0-9]+甲?"));
        }
        assertTrue(freeways > 40);
    }

    private static double near(double[] p, double[][] line) {
        double best = Double.MAX_VALUE;
        for (double[] q : line) best = Math.min(best, LargeRoads.metres(p, q));
        return best;
    }

    @Test public void aSectionCountsWhenItIsNamed() {
        LargeRoads.Stretch s = section("mr-74-1");
        for (String text : new String[] {"走台74線", "於臺74線靠左", "Take Provincial Highway 74", "Take Expressway 74 toward"}) {
            Map<LargeRoads.Stretch, Double> on = roads.on(s.line, text);
            assertEquals(text, 1, on.size());
            assertEquals(length(s.line), on.get(s), 150);
        }
        // The street below the viaduct has the same line and another name.
        assertTrue(roads.on(s.line, "走環中東路七段").isEmpty());
        assertTrue(roads.on(s.line, "走台740線").isEmpty());
    }

    @Test public void theOtherWayIsTheOtherCarriageway() {
        LargeRoads.Stretch s = section("mr-74-1");
        for (LargeRoads.Stretch on : roads.on(back(s.line), "台74線").keySet()) assertEquals("mr-74-2", on.id);
    }

    @Test public void aFreewayCountsWithoutItsNameWhenItIsLong() {
        LargeRoads.Stretch longest = null;
        for (LargeRoads.Stretch s : roads.barred) if (s.whole && (longest == null || length(s.line) > length(longest.line))) longest = s;
        assertTrue(roads.on(longest.line, "").containsKey(longest));
        // A few hundred metres are only taken for it if it is written there.
        List<double[]> some = new ArrayList<>();
        double sum = 0;
        for (int i = 0; i < longest.line.length && sum < 700; i++) {
            if (i > 0) {
                double[] a = longest.line[i - 1], b = longest.line[i];
                double far = LargeRoads.metres(a, b), t = Math.min(1, (700 - sum) / far);
                some.add(new double[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t});
                sum += far;
            } else some.add(longest.line[0]);
        }
        double[][] few = some.toArray(new double[0][]);
        assertTrue(roads.on(few, "走中山路").isEmpty());
        assertFalse(roads.on(few, "走國道1號").isEmpty());
    }

    @Test public void theCoastIsForLongWaysAlongIt() {
        double[] taichung = {24.1372, 120.6860}, taoyuan = {24.9937, 121.3010}, hualien = {23.99, 121.60}, yilan = {24.75, 121.75}, changhua = {24.08, 120.54};
        LargeRoads.Along north = roads.coast(taichung, taoyuan), south = roads.coast(taoyuan, taichung);
        assertNotNull(north);
        assertNotNull(south);
        assertTrue(north.north && !south.north);
        for (int i = 1; i < north.places.length; i++) assertTrue(north.places[i][0] > north.places[i - 1][0]);
        for (int i = 1; i < south.places.length; i++) assertTrue(south.places[i][0] < south.places[i - 1][0]);
        assertNull(roads.coast(hualien, yilan));
        assertNull(roads.coast(taichung, changhua));
        LargeRoads.Along whole = roads.coast(new double[] {22.99, 120.20}, new double[] {25.15, 121.40});
        assertTrue(whole.places.length <= LargeRoads.MOST);
    }

    @Test public void anotherFormatIsNotRead() {
        for (String bad : new String[] {"", "{}", "{\"format\":\"tw-large-motorcycle\",\"version\":2,\"barred\":[],\"along\":[]}"}) {
            try {
                LargeRoads.read(bad);
            } catch (org.json.JSONException e) {
                continue;
            }
            throw new AssertionError(bad);
        }
    }

    @Test public void linesAreEncodedPolylines() {
        double[][] line = LargeRoads.line("_p~iF~ps|U_ulLnnqC_mqNvxq`@");
        assertArrayEquals(new double[] {38.5, -120.2}, line[0], 1e-9);
        assertArrayEquals(new double[] {43.252, -126.453}, line[2], 1e-9);
    }
}
