package stats.time;

import stats.api.InvalidInputException;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The time scales. Minute and hour are counted on the raw logins, the others come from the continuous aggregates
 * of that period (see the migration V2__continuous_aggregates.sql).
 */
public enum Scale {
    MINUTE("1 minute", false),
    HOUR("1 hour", false),
    DAY("1 day", true),
    WEEK("1 week", true),
    MONTH("1 month", true),
    QUARTER("3 months", true),
    YEAR("1 year", true);

    public static final List<String> TIME_FRAME_SCALES = names(values());
    public static final List<String> PERIOD_SCALES = List.of("month", "quarter", "week", "day");

    private final String interval;
    private final boolean aggregated;

    Scale(String interval, boolean aggregated) {
        this.interval = interval;
        this.aggregated = aggregated;
    }

    /** The PostgreSQL interval of a bucket, server owned so safe to use in SQL */
    public String interval() {
        return interval;
    }

    /** Whether there are continuous aggregates of this scale */
    public boolean aggregated() {
        return aggregated;
    }

    public String lowerCase() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Scale parse(String value, List<String> allowed, String error) {
        if (value == null || !allowed.contains(value)) {
            throw new InvalidInputException(error);
        }
        return valueOf(value.toUpperCase(Locale.ROOT));
    }

    /** A Python like representation of a list, for the error messages of the Python server */
    public static String pythonList(List<String> values) {
        return "[" + String.join(", ", values.stream().map(v -> "'" + v + "'").toList()) + "]";
    }

    private static List<String> names(Scale[] scales) {
        return Arrays.stream(scales).map(Scale::lowerCase).toList();
    }
}
