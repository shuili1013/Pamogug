package tw.maps;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tw.maps.SpeedCameraData.Camera;

/**
 * What is ahead while driving without a destination. There is no route to look along, so it is what stands on the line
 * being driven and watches that direction, as in {@link SpeedCameraAlerter}. The metres are those driven so far, which
 * makes it look like a route to {@link CameraAhead}. No Android and nothing of Maps in here.
 */
final class Cruise {
    /** Without news for this long, or further on by this much at once, it begins anew. */
    private static final long GAP_MS = 10_000;
    private static final double JUMP_M = 300;
    /** So close it is not looked for any more: the pole beside the road is no longer ahead, and only driving on counts. */
    private static final double CLOSE_M = 60;
    /** It stays this long after it was passed, so that this can be told. */
    private static final double BEHIND_M = 60;
    /** Turned by more than this, it was another road. */
    private static final double TURNED = 50;

    private static final class Held {
        final CameraAhead.Item item;
        final double heading;

        Held(CameraAhead.Item item, double heading) {
            this.item = item; this.heading = heading;
        }
    }

    private double lat = Double.NaN, lng, heading = Double.NaN;
    private long before;
    private Set<String> seen = new HashSet<>();
    private List<Held> held = new ArrayList<>();
    /** How many metres have been driven. */
    double driven;

    void clear() {
        lat = heading = Double.NaN;
        driven = 0;
        seen = new HashSet<>();
        held = new ArrayList<>();
    }

    /** Either list may be null, when it is switched off. [speed] in m/s and [towards] in degrees, or NaN; in order of distance. */
    List<CameraAhead.Item> update(SpeedCameraData cameras, SpeedCameraData tech, double lat, double lng, double speed, double towards, long now) {
        double moved = Double.isNaN(this.lat) ? 0 : SpeedCameraAlerter.metres(this.lat, this.lng, lat, lng);
        if (now - before > GAP_MS || moved > JUMP_M) {
            clear();
            moved = 0;
        }
        before = now;
        this.lat = lat;
        this.lng = lng;
        driven += moved;
        // Standing still there is no direction, and it is the one from before.
        if (!Double.isNaN(towards) && (speed >= 2 || Double.isNaN(heading))) heading = towards;
        if (Double.isNaN(heading)) return new ArrayList<>();

        Set<String> found = new HashSet<>();
        List<CameraPlace> places = CameraPlace.of(
                ahead(cameras, speed, SpeedCameraAlerter.SECONDS_AHEAD, SpeedCameraAlerter.MIN_REACH_M, SpeedCameraAlerter.MAX_REACH_M, found),
                ahead(tech, speed, SpeedCameraAlerter.TECH_SECONDS_AHEAD, SpeedCameraAlerter.TECH_MIN_REACH_M, SpeedCameraAlerter.TECH_MAX_REACH_M, found));
        seen = found;

        Map<Long, Held> next = new HashMap<>();
        for (CameraPlace place : places) {
            long id = id(place);
            next.put(id, new Held(new CameraAhead.Item(id, (int) Math.round(place.metres), place), heading));
        }
        for (Held old : held) {
            double left = old.item.metres - driven;
            if (left > CLOSE_M || left < -BEHIND_M || turned(old.heading, heading) > TURNED) continue;
            next.put(old.item.id, old);
        }
        held = new ArrayList<>(next.values());
        held.sort((a, b) -> Integer.compare(a.item.metres, b.item.metres));
        List<CameraAhead.Item> items = new ArrayList<>();
        for (Held h : held) items.add(h.item);
        return items;
    }

    /** Those that were ahead the last time as well: at a bend many are for a moment. */
    private List<RouteCameras.Pass> ahead(SpeedCameraData data, double speed, double seconds, double least, double most, Set<String> found) {
        List<RouteCameras.Pass> out = new ArrayList<>();
        double reach = Double.isNaN(speed) ? least : Math.max(least, Math.min(most, speed * seconds));
        // Once it is there it does not go away because the car gets slower.
        for (Camera c : SpeedCameraAlerter.ahead(data, lat, lng, heading, most)) {
            double metres = SpeedCameraAlerter.ahead(c, lat, lng, heading);
            boolean known = seen.contains(c.id);
            if (metres > reach && !known) continue;
            found.add(c.id);
            if (known) out.add(new RouteCameras.Pass(c, driven + metres, 0, heading));
        }
        return out;
    }

    /** The same for the same place as long as one camera of it is the same, and above 0. */
    private static long id(CameraPlace place) {
        String first = null;
        for (String id : place.ids()) if (first == null || id.compareTo(first) < 0) first = id;
        return (first.hashCode() & 0x7FFFFFFFL) + 1;
    }

    private static double turned(double a, double b) { return Math.abs(((a - b) % 360 + 540) % 360 - 180); }
}
