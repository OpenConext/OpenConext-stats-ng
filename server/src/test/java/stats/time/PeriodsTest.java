package stats.time;

import org.junit.jupiter.api.Test;
import stats.api.InvalidInputException;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PeriodsTest {

    private static void assertRange(String period, String from, String to) {
        Periods.Range range = Periods.range(period);
        assertEquals(Instant.parse(from), range.from(), period);
        assertEquals(Instant.parse(to), range.to(), period);
    }

    @Test
    void ranges() {
        assertRange("2017", "2017-01-01T00:00:00Z", "2018-01-01T00:00:00Z");
        assertRange("2017q4", "2017-10-01T00:00:00Z", "2018-01-01T00:00:00Z");
        assertRange("2017M12", "2017-12-01T00:00:00Z", "2018-01-01T00:00:00Z");
        assertRange("2016W41", "2016-10-10T00:00:00Z", "2016-10-17T00:00:00Z");
        // ISO week 1 of 2016 starts in 2016, of 2015 in 2014; 2015 has 53 weeks
        assertRange("2016W1", "2016-01-04T00:00:00Z", "2016-01-11T00:00:00Z");
        assertRange("2015W1", "2014-12-29T00:00:00Z", "2015-01-05T00:00:00Z");
        assertRange("2015W53", "2015-12-28T00:00:00Z", "2016-01-04T00:00:00Z");
        assertRange("2016D287", "2016-10-13T00:00:00Z", "2016-10-14T00:00:00Z");
    }

    @Test
    void invalid() {
        for (String period : new String[]{"bogus", "2017X1", "2017M13", "2017Q5", "2017Q", "20171"}) {
            assertThrows(InvalidInputException.class, () -> Periods.range(period), period);
        }
    }

    @Test
    void exactScale() {
        for (String period : new String[]{"2017", "2016Q1", "2017Q4", "2016M2", "2017M12", "2016W41", "2015W53",
                "2016D287"}) {
            Periods.Range range = Periods.range(period);
            assertEquals(Optional.of(Periods.scale(period)), Periods.exactScale(range.from(), range.to()), period);
            assertEquals(Optional.empty(), Periods.exactScale(range.from(), range.to().minusSeconds(1)), period);
            assertEquals(Optional.empty(), Periods.exactScale(range.from().plusSeconds(1), range.to()), period);
        }
        // a week from Tuesday, three months that are not a quarter, a year from February
        assertEquals(Optional.empty(), exactScale("2016-10-11T00:00:00Z", "2016-10-18T00:00:00Z"));
        assertEquals(Optional.empty(), exactScale("2016-02-01T00:00:00Z", "2016-05-01T00:00:00Z"));
        assertEquals(Optional.empty(), exactScale("2016-02-01T00:00:00Z", "2017-02-01T00:00:00Z"));
    }

    private static Optional<Scale> exactScale(String from, String to) {
        return Periods.exactScale(Instant.parse(from), Instant.parse(to));
    }

    @Test
    void dates() {
        assertEquals(Instant.parse("2016-08-14T00:00:00Z"), Periods.parseDate("from", "2016-08-14", true, null));
        assertEquals(Instant.parse("2016-08-04T00:00:00Z"), Periods.parseDate("from", "2016/8/4", true, null));
        assertEquals(Instant.ofEpochSecond(1468793490), Periods.parseDate("from", "1468793490", true, null));
        assertThrows(InvalidInputException.class, () -> Periods.parseDate("from", null, true, null));
        assertThrows(InvalidInputException.class, () -> Periods.parseDate("from", "yesterday", true, null));
    }

    @Test
    void epoch() {
        Instant instant = Instant.parse("2017-01-01T00:00:00Z");
        assertEquals("2017-01-01T00:00:00Z", Epoch.of(null).format(instant));
        assertEquals(1483228800000L, Epoch.of("ms").format(instant));
        assertEquals(1483228800L, Epoch.of("s").format(instant));
        assertThrows(InvalidInputException.class, () -> Epoch.of("bogus"));
    }
}
