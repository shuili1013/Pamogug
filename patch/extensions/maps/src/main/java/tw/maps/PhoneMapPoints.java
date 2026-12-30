package tw.maps;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The points on the phone's map while nothing is navigated, if that is switched on in Pamogug. They are labels like those
 * of the cameras on a route, made with what Maps has for its own. It looks where the map is a few times a second, only
 * while Maps can be seen, and does nothing but that as long as the map stands still.
 */
public final class PhoneMapPoints {
    private static final String TAG = "PhoneMapPoints";
    private static final long LOOK_MS = 400;
    /** After so many failures it is over until Maps is opened anew: never in the way of the map itself. */
    private static final int ENOUGH = 3;

    /** What hands out the parts of the map: of the screen (ndg) and of the app (nht). */
    private static WeakReference<Object> screen = new WeakReference<>(null);
    private static WeakReference<Object> app = new WeakReference<>(null);
    private static WeakReference<Activity> activity = new WeakReference<>(null);
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Map<String, Object> shown = new HashMap<>();
    private static Object maker, holder;
    private static PointsInView view;
    private static Points of;
    private static boolean registered, dark, speed, tech;
    private static int failed;

    private PhoneMapPoints() {}

    /** A screen of Maps [of] is being made, with all it is made of ([parts] and [common], and an[other] of which nothing is needed). On the main thread. */
    public static void made(Object parts, Object common, Object other, Activity of) {
        try {
            // Others of its screens have no map of their own.
            if (!of.getClass().getName().equals("com.google.android.maps.MapsActivity")) return;
            screen = new WeakReference<>(parts); app = new WeakReference<>(common); activity = new WeakReference<>(of);
            forget();
            if (registered) return;
            Application whole = of.getApplication();
            if (whole == null) return;
            registered = true;
            whole.registerActivityLifecycleCallbacks(new Seen());
        } catch (Throwable t) {
            Log.w(TAG, "not followed", t);
        }
    }

    private static final class Seen implements Application.ActivityLifecycleCallbacks {
        @Override public void onActivityResumed(Activity a) {
            if (a != activity.get()) return;
            failed = 0;
            main.removeCallbacks(look);
            main.postDelayed(look, LOOK_MS);
        }
        @Override public void onActivityPaused(Activity a) { if (a == activity.get()) main.removeCallbacks(look); }
        @Override public void onActivityDestroyed(Activity a) { if (a == activity.get()) { main.removeCallbacks(look); forget(); } }
        @Override public void onActivityCreated(Activity a, Bundle state) {}
        @Override public void onActivityStarted(Activity a) {}
        @Override public void onActivityStopped(Activity a) {}
        @Override public void onActivitySaveInstanceState(Activity a, Bundle state) {}
    }

    /** The labels went with their map. */
    private static void forget() {
        shown.clear();
        maker = null; holder = null; view = null; of = null;
    }

    private static final Runnable look = new Runnable() {
        @Override public void run() {
            try {
                follow();
                failed = 0;
            } catch (Throwable t) {
                Log.w(TAG, "points not shown", t);
                if (++failed >= ENOUGH) { clear(); return; }
            }
            main.postDelayed(this, LOOK_MS);
        }
    };

    private static void follow() throws ReflectiveOperationException {
        Activity here = activity.get();
        Object parts = screen.get();
        if (here == null || parts == null) return;
        boolean cars = ManagerSettings.speedCameras(here), local = ManagerSettings.techEnforcement(here);
        // While navigating those on the route are there, and more would only be in the way.
        if (!ManagerSettings.cruiseOnPhone(here) || !cars && !local || SpeedCameraAlerts.navigating()) {
            clear();
            return;
        }
        Points points = PointsStore.get(here.getApplicationContext());
        if (points == null) return;
        Object at = camera(parts);
        if (at == null) return;
        Object middle = NativeCameraEvents.get(at, "a");
        double lat = (double) NativeCameraEvents.get(middle, "a"), lng = (double) NativeCameraEvents.get(middle, "b");
        float zoom = (float) NativeCameraEvents.get(at, "h");
        boolean night = (here.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (night != dark || cars != speed || local != tech || points != of) {
            clear();
            dark = night; speed = cars; tech = local; of = points;
        }
        DisplayMetrics size = here.getResources().getDisplayMetrics();
        PointsInView now = PointsInView.of(lat, lng, zoom, size.widthPixels / size.density, size.heightPixels / size.density);
        if (view != null && view.covers(now)) return;
        show(here, parts, now.find(points, cars, local), size.density);
        view = now;
        Log.i(TAG, shown.size() + " points at zoom " + zoom);
    }

    /** Where the map is (bkii), as Maps asks itself (aqft.a). */
    private static Object camera(Object parts) throws ReflectiveOperationException {
        Object at = NativeCameraEvents.call(part(parts, "aa"), "a");
        return at != null ? at : NativeCameraEvents.call(part(parts, "J"), "d");
    }

    /** What the provider [name] gives. */
    private static Object part(Object of, String name) throws ReflectiveOperationException {
        return NativeCameraEvents.call(NativeCameraEvents.declared(of, name).get(of), "a");
    }

    private static void show(Context context, Object parts, List<PointsInView.Mark> marks, float density) throws ReflectiveOperationException {
        Set<String> wanted = new HashSet<>();
        for (PointsInView.Mark mark : marks) wanted.add(mark.id);
        for (Iterator<Map.Entry<String, Object>> i = shown.entrySet().iterator(); i.hasNext(); ) {
            Map.Entry<String, Object> old = i.next();
            if (wanted.contains(old.getKey())) continue;
            i.remove();
            NativeCameraEvents.call(old.getValue(), "b");
        }
        if (marks.isEmpty() || maker == null && !ready(context, parts)) return;
        for (PointsInView.Mark mark : marks) {
            if (shown.containsKey(mark.id)) continue;
            Object label = NativeCameraUi.place(maker, holder, mark.lat, mark.lng, NativeCameraIcons.icon(mark.kind, NativeCameraIcons.MARKER_DP, density, true, dark));
            if (label != null) shown.put(mark.id, label);
        }
    }

    /** False as long as the map has nothing to draw labels with. */
    private static boolean ready(Context context, Object parts) throws ReflectiveOperationException {
        Object common = app.get();
        if (common == null) return false;
        Object map = NativeCameraEvents.call(part(parts, "ah"), "c"), pictures = NativeCameraEvents.get(map, "F");
        // Not straight from bkhv: this one also has the labels placed (ltf.u), which on the plain map nothing else asks for.
        Object labels = part(parts, "lD");
        if (pictures == null || labels == null) return false;
        maker = NativeCameraUi.maker(context, pictures, labels, part(common, "J"), part(common, "f"), part(common, "iR"));
        holder = part(parts, "kW");
        return true;
    }

    private static void clear() {
        view = null;
        if (shown.isEmpty()) return;
        List<Object> all = new ArrayList<>(shown.values());
        shown.clear();
        for (Object label : all) {
            try {
                NativeCameraEvents.call(label, "b");
            } catch (Throwable t) {
                Log.w(TAG, "a point stays", t);
            }
        }
    }
}
