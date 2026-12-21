package stats.time;

import stats.api.InvalidInputException;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The periods and dates of the API. All in UTC.
 * <p>
 * A period is a year, optionally followed by a day (D), ISO week (W), month (M) or quarter (Q) number: 2017,
 * 2017D287, 2017W41, 2017M9, 2017Q4. Dates are either yyyy-MM-dd (also with / or .) or seconds since the epoch.
 */
public final class Periods {

    public static final String PERIOD_REGEX = "\\d{4}[QMWD]{0,1}\\d{0,3}$";

    private static final Pattern PERIOD = Pattern.compile("\\d{4}[QMWD]?\\d{0,3}", Pattern.CASE_INSENSITIVE);
    private static final Pattern DATE = Pattern.compile("(\\d{4})[/.-](\\d{1,2})[/.-](\\d{1,2})");

    private Periods() {
    }

    /** The start (inclusive) and end (exclusive) of a period */
    public record Range(Instant from, Instant to) {
    }

    public static void validatePeriod(String period) {
        if (period == null || !PERIOD.matcher(period).matches()) {
            throw new InvalidInputException(String.format("Invalid period %s. Must match %s",
                    period == null ? "" : period, PERIOD_REGEX));
        }
    }

    /** The scale of a period: year, quarter, month, week or day */
    public static Scale scale(String period) {
        validatePeriod(period);
        if (period.length() == 4) {
            return Scale.YEAR;
        }
        return switch (Character.toLowerCase(period.charAt(4))) {
            case 'd' -> Scale.DAY;
            case 'w' -> Scale.WEEK;
            case 'm' -> Scale.MONTH;
            case 'q' -> Scale.QUARTER;
            default -> throw new InvalidInputException(String.format("Invalid period %s. Must match %s",
                    period, PERIOD_REGEX));
        };
    }

    public static Range range(String period) {
        Scale scale = scale(period);
        int year = Integer.parseInt(period.substring(0, 4));
        try {
            if (scale == Scale.YEAR) {
                LocalDate start = LocalDate.of(year, 1, 1);
                return range(start, start.plusYears(1));
            }
            String number = period.substring(5);
            if (number.isEmpty()) {
                throw new InvalidInputException(String.format("Invalid period %s. Missing the %s number",
                        period, scale.name().toLowerCase(Locale.ROOT)));
            }
            int n = Integer.parseInt(number);
            return switch (scale) {
                case DAY -> {
                    LocalDate start = LocalDate.of(year, 1, 1).plusDays(n - 1L);
                    yield range(start, start.plusDays(1));
                }
                case WEEK -> {
                    LocalDate start = LocalDate.of(year, 1, 4)
                            .with(IsoFields.WEEK_OF_WEEK_BASED_YEAR, n)
                            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                    yield range(start, start.plusWeeks(1));
                }
                case MONTH -> {
                    LocalDate start = LocalDate.of(year, n, 1);
                    yield range(start, start.plusMonths(1));
                }
                case QUARTER -> {
                    if (n < 1 || n > 4) {
                        throw new InvalidInputException(String.format("Invalid quarter %s in period %s", n, period));
                    }
                    LocalDate start = LocalDate.of(year, 1 + (n - 1) * 3, 1);
                    yield range(start, start.plusMonths(3));
                }
                default -> throw new IllegalStateException("Unexpected scale " + scale);
            };
        } catch (DateTimeException e) {
            throw new InvalidInputException(String.format("Invalid period %s. %s", period, e.getMessage()));
        }
    }

    /** The scale of which [from, to) is exactly one bucket, empty for any other range */
    public static Optional<Scale> exactScale(Instant from, Instant to) {
        Range requested = new Range(from, to);
        LocalDate start = from.atZone(ZoneOffset.UTC).toLocalDate();
        if (requested.equals(range(start, start.plusDays(1)))) {
            return Optional.of(Scale.DAY);
        }
        if (start.getDayOfWeek() == DayOfWeek.MONDAY && requested.equals(range(start, start.plusWeeks(1)))) {
            return Optional.of(Scale.WEEK);
        }
        if (start.getDayOfMonth() != 1) {
            return Optional.empty();
        }
        if (requested.equals(range(start, start.plusMonths(1)))) {
            return Optional.of(Scale.MONTH);
        }
        if (start.getMonthValue() % 3 == 1 && requested.equals(range(start, start.plusMonths(3)))) {
            return Optional.of(Scale.QUARTER);
        }
        if (start.getMonthValue() == 1 && requested.equals(range(start, start.plusYears(1)))) {
            return Optional.of(Scale.YEAR);
        }
        return Optional.empty();
    }

    private static Range range(LocalDate start, LocalDate end) {
        return new Range(start.atStartOfDay(ZoneOffset.UTC).toInstant(), end.atStartOfDay(ZoneOffset.UTC).toInstant());
    }

    /**
     * A date parameter: yyyy-MM-dd or seconds since the epoch. Truncated to seconds, like the Python server.
     *
     * @return the date, or now when the value is empty and not required
     */
    public static Instant parseDate(String key, String value, boolean required, String message) {
        if (value == null || value.isBlank()) {
            if (required) {
                throw new InvalidInputException(message != null ? message : key + " is required.");
            }
            return Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        }
        Matcher matcher = DATE.matcher(value);
        try {
            if (matcher.matches()) {
                return LocalDate.of(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)),
                        Integer.parseInt(matcher.group(3))).atStartOfDay(ZoneOffset.UTC).toInstant();
            }
            return Instant.ofEpochSecond(Long.parseLong(value.trim()));
        } catch (NumberFormatException | DateTimeException e) {
            throw new InvalidInputException(String.format("Invalid %s: %s", key, value));
        }
    }
}
