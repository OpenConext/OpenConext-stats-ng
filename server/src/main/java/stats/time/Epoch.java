package stats.time;

import stats.api.InvalidInputException;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * The format of the time in the responses, the epoch parameter of the InfluxDB API: absent gives RFC3339
 * ("2017-01-01T00:00:00Z"), otherwise the number of h(ours), m(inutes), s(econds), ms, u (microseconds) or ns since
 * the epoch.
 */
public final class Epoch {

    private static final DateTimeFormatter RFC3339 = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'")
            .withZone(ZoneOffset.UTC);

    private final String precision;

    private Epoch(String precision) {
        this.precision = precision;
    }

    public static Epoch of(String precision) {
        if (precision == null || precision.isBlank()) {
            return new Epoch(null);
        }
        return switch (precision) {
            case "h", "m", "s", "ms", "u", "ns" -> new Epoch(precision);
            default -> throw new InvalidInputException(
                    "Invalid epoch " + precision + ". Must be one of ['h', 'm', 's', 'ms', 'u', 'ns']");
        };
    }

    public Object format(Instant instant) {
        if (precision == null) {
            return RFC3339.format(instant);
        }
        long seconds = instant.getEpochSecond();
        long nanos = instant.getNano();
        return switch (precision) {
            case "h" -> seconds / 3600;
            case "m" -> seconds / 60;
            case "s" -> seconds;
            case "ms" -> instant.toEpochMilli();
            case "u" -> seconds * 1_000_000L + nanos / 1_000;
            case "ns" -> seconds * 1_000_000_000L + nanos;
            default -> throw new IllegalStateException(precision);
        };
    }
}
