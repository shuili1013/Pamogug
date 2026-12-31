package tw.maps;

/** What the alerts say, as short as it can be. A number that is not known is left out. Nothing of Android or Maps in here. */
final class Sentences {
    /** For a speed that is not known. */
    static final int UNKNOWN = -1;

    private Sentences() {}

    /** [place] is so many [metres] ahead, going [speed] km/h. */
    static String ahead(CameraPlace place, int metres, int speed, boolean chinese) {
        String away = away(metres, chinese), what;
        boolean limited = place.speed && place.limit > 0;
        switch (place.kind) {
            case ZONE: what = chinese ? limited ? "區間測速 " : "進入區間測速" : "Average speed check"; break;
            case SPEED: what = chinese ? limited ? "測速 " : "有測速照相" : "Speed camera"; break;
            default:
                String caught = place.caught(chinese);
                what = chinese ? limited ? "科技執法，測速 " : "有科技執法" + (caught.isEmpty() ? "" : "，取締" + caught) : "Traffic enforcement";
                if (!chinese && !limited && !caught.isEmpty()) away += ", " + caught;
        }
        // The longest of them does without the units.
        String unit = place.kind == CameraPlace.Kind.ENFORCEMENT ? "" : " 公里";
        String limit = !limited ? "" : chinese ? place.limit + unit : ", limit " + place.limit;
        if (limited && place.slow > 0) limit += (chinese ? "，慢車道 " : ", slow lane ") + place.slow + (chinese ? unit : "");
        // Where nobody measures it, it does not matter.
        String now = !place.speed || speed < 0 ? "" : chinese ? "，目前時速 " + speed + unit : ". Your speed is " + speed;
        return chinese ? away + "後" + what + limit + now : what + " in " + away + limit + now;
    }

    /** As CameraAhead.text, for the ear. */
    private static String away(int metres, boolean chinese) {
        String text = CameraAhead.text(metres, chinese).replace(".0 ", " ");
        return chinese ? text : text.endsWith(" km") ? text.replace(" km", text.equals("1 km") ? " kilometer" : " kilometers") : text.replace(" m", " meters");
    }

    static String speeding(int speed, int limit, boolean chinese) {
        return chinese ? "超速了，目前時速 " + speed + "，速限 " + limit : "You are speeding. " + speed + ", limit " + limit;
    }

    static String entered(int limit, boolean chinese) {
        return (chinese ? "進入區間測速" : "Average speed check") + (limit <= 0 ? "" : (chinese ? "，速限 " + limit + " 公里" : ", limit " + limit));
    }

    static String average(int average, int limit, boolean chinese) {
        return chinese ? "平均時速 " + average + "，超過速限 " + limit : "Average speed " + average + ", limit " + limit;
    }

    static String left(int average, boolean chinese) {
        return (chinese ? "離開區間測速" : "End of average speed check") + (average < 0 ? "" : (chinese ? "，平均時速 " : ", average ") + average);
    }

    static String passed(boolean chinese) { return chinese ? "已通過" : "Passed"; }
}
