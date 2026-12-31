package tw.maps;

import android.content.Context;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The roads a motorcycle over 250 cc may not take, and where to pass to keep off them: freeways, and sections of six
 * expressways. Made by tools/large_motorcycles, which says where it is from.
 */
final class LargeRoads {
    private static final String TAG = "PamogugRoute", FILE = "tw_large_motorcycle/roads.json";
    private static final double METRES = 111_194, CELL = 0.0025;
    /** How far the line of Maps may be from that of OpenStreetMap, how alike the direction (cosine), and how often it is looked. */
    private static final double BESIDE = 12, ALIKE = 0.94, EVERY = 60;
    /**
     * What is less is a road beside or below, or a ramp. A freeway counts without its name from the longer distance on;
     * an expressway on a viaduct never does, as the street below has the same line.
     */
    private static final double FREEWAY = 300, FREEWAY_UNNAMED = 1500, SECTION = 700;
    private static final Pattern FREEWAY_NAME = Pattern.compile("國道|国道|高速公路|Freeway|Fwy|National H");

    static final class Stretch {
        final String id, road;
        /** Barred all along, not only between two interchanges. */
        final boolean whole;
        final double[][] line;
        /** Any one of these leads round it, the best first. */
        final double[][] past;
        private final Pattern name;

        Stretch(String id, String road, boolean whole, double[][] line, double[][] past) {
            this.id = id; this.road = road; this.whole = whole; this.line = line; this.past = past;
            String number = road.replaceAll("\\D", "");
            name = whole ? FREEWAY_NAME : Pattern.compile("[台臺]" + number + "(?!\\d)|(Highway|Hwy|Route|Expressway|Expy)\\.? ?" + number + "(?!\\d)|快速(道路|公路)" + number + "(?!\\d)");
        }
    }

    /** Places on an expressway that is open, in the order they are driven, to the north or to the south. */
    static final class Along {
        final String road;
        final boolean north;
        final double[][] places;

        Along(String road, boolean north, double[][] places) { this.road = road; this.north = north; this.places = places; }
    }

    private static final class Piece {
        final Stretch of;
        final double[] from, to;
        Piece(Stretch of, double[] from, double[] to) { this.of = of; this.from = from; this.to = to; }
    }

    final List<Stretch> barred;
    final List<Along> along;
    private final Map<Long, List<Piece>> cells = new HashMap<>();
    private static LargeRoads held;
    private static boolean tried;

    LargeRoads(List<Stretch> barred, List<Along> along) {
        this.barred = barred; this.along = along;
        for (Stretch s : barred) for (int i = 1; i < s.line.length; i++) {
            double[] a = s.line[i - 1], b = s.line[i];
            Piece piece = new Piece(s, a, b);
            int steps = (int) (Math.max(Math.abs(b[0] - a[0]), Math.abs(b[1] - a[1])) / CELL * 2) + 1;
            long last = Long.MIN_VALUE;
            for (int k = 0; k <= steps; k++) {
                long cell = cell(Math.round((a[0] + (b[0] - a[0]) * k / steps) / CELL), Math.round((a[1] + (b[1] - a[1]) * k / steps) / CELL));
                if (cell != last) cells.computeIfAbsent(cell, c -> new ArrayList<>()).add(piece);
                last = cell;
            }
        }
    }

    /** Null if they are missing: then nothing is checked. */
    static synchronized LargeRoads get(Context app) {
        if (!tried) {
            tried = true;
            try (InputStream in = app.getAssets().open(FILE)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] some = new byte[8192];
                for (int n; (n = in.read(some)) > 0; ) out.write(some, 0, n);
                held = read(out.toString("UTF-8"));
                Log.i(TAG, held.barred.size() + " barred lines");
            } catch (IOException | JSONException | RuntimeException e) {
                Log.w(TAG, "barred roads not read", e);
            }
        }
        return held;
    }

    static LargeRoads read(String text) throws JSONException {
        JSONObject all = new JSONObject(text);
        if (!"tw-large-motorcycle".equals(all.optString("format")) || all.optInt("version") != 1) throw new JSONException("another format");
        List<Stretch> barred = new ArrayList<>();
        JSONArray list = all.getJSONArray("barred");
        for (int i = 0; i < list.length(); i++) {
            JSONObject s = list.getJSONObject(i);
            barred.add(new Stretch(s.getString("id"), s.getString("road"), s.getBoolean("whole"), line(s.getString("line")), line(s.optString("past"))));
        }
        List<Along> along = new ArrayList<>();
        list = all.getJSONArray("along");
        for (int i = 0; i < list.length(); i++) {
            JSONObject s = list.getJSONObject(i);
            along.add(new Along(s.getString("road"), s.getString("way").equals("N"), line(s.getString("line"))));
        }
        return new LargeRoads(barred, along);
    }

    /** An encoded polyline of 1e-5 degrees. */
    static double[][] line(String s) {
        List<double[]> out = new ArrayList<>();
        int[] at = new int[2];
        for (int i = 0; i < s.length(); ) {
            for (int k = 0; k < 2; k++) {
                int value = 0, shift = 0, c;
                do { c = s.charAt(i++) - 63; value |= (c & 31) << shift; shift += 5; } while (c >= 32);
                at[k] += (value & 1) != 0 ? ~(value >> 1) : value >> 1;
            }
            out.add(new double[] {at[0] / 1e5, at[1] / 1e5});
        }
        return out.toArray(new double[0][]);
    }

    /**
     * What a way takes of them: which, by the first stretch of each road or section, in the order they come, with the
     * metres on it. [text] is all that is written in its directions.
     */
    Map<Stretch, Double> on(double[][] way, String text) {
        Map<String, Stretch> first = new LinkedHashMap<>();
        Map<String, Double> metres = new HashMap<>();
        for (int i = 1; i < way.length; i++) {
            double[] a = way[i - 1], b = way[i];
            double far = metres(a, b);
            if (far < 1) continue;
            int steps = (int) (far / EVERY) + 1;
            for (int k = 0; k < steps; k++) {
                double t = (k + 0.5) / steps;
                Stretch s = at(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, heading(a, b));
                if (s == null) continue;
                String key = s.whole ? s.road : s.id;
                first.putIfAbsent(key, s);
                metres.merge(key, far / steps, Double::sum);
            }
        }
        double freeways = 0;
        for (Map.Entry<String, Stretch> e : first.entrySet()) if (e.getValue().whole) freeways += metres.get(e.getKey());
        Map<Stretch, Double> out = new LinkedHashMap<>();
        for (Map.Entry<String, Stretch> e : first.entrySet()) {
            Stretch s = e.getValue();
            boolean named = s.name.matcher(text).find();
            if (s.whole ? freeways >= FREEWAY_UNNAMED || named && freeways >= FREEWAY : named && metres.get(e.getKey()) >= SECTION) out.put(s, metres.get(e.getKey()));
        }
        return out;
    }

    private Stretch at(double lat, double lng, double heading) {
        long y = Math.round(lat / CELL), x = Math.round(lng / CELL);
        double shrink = Math.cos(Math.toRadians(lat)), best = BESIDE;
        Stretch found = null;
        for (long a = -1; a <= 1; a++) for (long b = -1; b <= 1; b++) {
            for (Piece p : cells.getOrDefault(cell(y + a, x + b), Collections.emptyList())) {
                double e = (p.to[1] - p.from[1]) * shrink, n = p.to[0] - p.from[0], whole = e * e + n * n;
                if (whole == 0 || Math.cos(Math.atan2(e, n) - heading) < ALIKE) continue;
                double pe = (lng - p.from[1]) * shrink, pn = lat - p.from[0], t = Math.max(0, Math.min(1, (pe * e + pn * n) / whole));
                double off = Math.hypot(pe - t * e, pn - t * n) * METRES;
                if (off < best) { best = off; found = p.of; }
            }
        }
        return found;
    }

    /** How many times slower the way to the expressway is, and how much of it there has to be. */
    private static final double SLOWER = 1.6, SHORTEST = 25_000, REACH = 45_000;
    static final int MOST = 23;

    /** Places on an expressway along the coast for a long way north or south, or null if it is not one for that. */
    Along coast(double[] from, double[] to) {
        for (Along a : along) {
            if (a.north != to[0] > from[0]) continue;
            int on = -1, off = -1;
            double least = metres(from, to) * SLOWER;
            for (int i = 0; i < a.places.length; i++) {
                double far = metres(from, a.places[i]), driven = 0;
                if (far > REACH) continue;
                for (int j = i + 1; j < a.places.length; j++) {
                    driven += metres(a.places[j - 1], a.places[j]);
                    double left = metres(a.places[j], to);
                    if (driven < SHORTEST || left > REACH || far * SLOWER + driven + left * SLOWER >= least) continue;
                    least = far * SLOWER + driven + left * SLOWER;
                    on = i; off = j;
                }
            }
            if (on < 0) continue;
            int n = Math.min(MOST, off - on + 1);
            double[][] some = new double[n][];
            for (int i = 0; i < n; i++) some[i] = a.places[on + (int) Math.round(i * (off - on) / (n - 1.0))];
            return new Along(a.road, a.north, some);
        }
        return null;
    }

    static double metres(double[] a, double[] b) {
        return Math.hypot(b[0] - a[0], (b[1] - a[1]) * Math.cos(Math.toRadians(a[0]))) * METRES;
    }

    private static double heading(double[] a, double[] b) {
        return Math.atan2((b[1] - a[1]) * Math.cos(Math.toRadians(a[0])), b[0] - a[0]);
    }

    private static long cell(long y, long x) { return y * 1_000_003L + x; }
}
