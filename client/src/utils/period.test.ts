import { describe, expect, it } from 'vitest';

import type { LoginCount } from '../api/stats';
import { summarize, toBuckets } from './buckets';
import {
    bucketLabel,
    isoWeek,
    latestWindow,
    moveWindow,
    shift,
    startOf,
    windowLabel,
} from './period';

const utc = (iso: string) => new Date(iso);

describe('period', () => {
    it('starts buckets like the server, in UTC', () => {
        const date = utc('2017-08-17T13:45:12Z'); // a Thursday
        expect(startOf(date, 'minute').toISOString()).toBe(
            '2017-08-17T13:45:00.000Z',
        );
        expect(startOf(date, 'hour').toISOString()).toBe(
            '2017-08-17T13:00:00.000Z',
        );
        expect(startOf(date, 'day').toISOString()).toBe(
            '2017-08-17T00:00:00.000Z',
        );
        expect(startOf(date, 'week').toISOString()).toBe(
            '2017-08-14T00:00:00.000Z',
        );
        expect(startOf(date, 'month').toISOString()).toBe(
            '2017-08-01T00:00:00.000Z',
        );
        expect(startOf(date, 'quarter').toISOString()).toBe(
            '2017-07-01T00:00:00.000Z',
        );
        expect(startOf(date, 'year').toISOString()).toBe(
            '2017-01-01T00:00:00.000Z',
        );
        // a Sunday belongs to the week of the Monday before
        expect(startOf(utc('2017-08-20T23:00:00Z'), 'week').toISOString()).toBe(
            '2017-08-14T00:00:00.000Z',
        );
    });

    it('shifts by buckets', () => {
        expect(
            shift(utc('2017-11-01T00:00:00Z'), 'quarter', 1).toISOString(),
        ).toBe('2018-02-01T00:00:00.000Z');
        expect(
            shift(utc('2017-01-02T00:00:00Z'), 'week', -1).toISOString(),
        ).toBe('2016-12-26T00:00:00.000Z');
    });

    it('has windows that end after the current bucket', () => {
        const now = utc('2017-08-17T13:45:12Z');
        const window = latestWindow('day', now);
        expect(window.to.toISOString()).toBe('2017-08-18T00:00:00.000Z');
        expect(window.from.toISOString()).toBe('2017-05-20T00:00:00.000Z');
        const earlier = moveWindow(window, 'day', -1);
        expect(earlier.to.toISOString()).toBe(window.from.toISOString());
    });

    it('numbers ISO weeks', () => {
        expect(isoWeek(utc('2016-10-10T00:00:00Z'))).toEqual({
            year: 2016,
            week: 41,
        });
        expect(isoWeek(utc('2015-12-28T00:00:00Z'))).toEqual({
            year: 2015,
            week: 53,
        });
        expect(isoWeek(utc('2014-12-29T00:00:00Z'))).toEqual({
            year: 2015,
            week: 1,
        });
        expect(
            bucketLabel(utc('2017-07-01T00:00:00Z').getTime(), 'quarter', 'en'),
        ).toBe('Q3 2017');
        expect(
            bucketLabel(utc('2016-10-10T00:00:00Z').getTime(), 'week', 'en'),
        ).toBe('W41 2016');
    });

    // Intl puts thin spaces around the dash
    const spaces = (text: string) => text.replace(/\s/g, ' ');

    it('labels a window in short', () => {
        const window = {
            from: utc('2026-01-01T00:00:00Z'),
            to: utc('2027-01-01T00:00:00Z'),
        };
        expect(spaces(windowLabel(window, 'month', 'en'))).toBe(
            'Jan – Dec 2026',
        );
        expect(
            spaces(
                windowLabel(
                    { from: utc('2022-01-01T00:00:00Z'), to: window.to },
                    'year',
                    'en',
                ),
            ),
        ).toBe('2022 – 2026');
    });
});

describe('buckets', () => {
    it('fills the buckets without logins and stops at now', () => {
        const window = {
            from: utc('2017-01-01T00:00:00Z'),
            to: utc('2017-07-01T00:00:00Z'),
        };
        const rows: LoginCount[] = [
            { time: utc('2017-02-01T00:00:00Z').getTime(), count_user_id: 4 },
            { time: utc('2017-04-01T00:00:00Z').getTime(), count_user_id: 6 },
            // unique counts are ignored
            {
                time: utc('2017-04-01T00:00:00Z').getTime(),
                distinct_count_user_id: 3,
            },
        ];
        const buckets = toBuckets(
            rows,
            window,
            'month',
            utc('2017-04-15T00:00:00Z'),
        );
        expect(buckets.map((b) => b.count)).toEqual([0, 4, 0, 6]);
        expect(summarize(buckets)).toEqual({
            total: 10,
            peak: buckets[3],
            average: 3,
        });
    });

    it('leaves out the current minute', () => {
        const window = {
            from: utc('2017-01-01T10:00:00Z'),
            to: utc('2017-01-01T10:05:00Z'),
        };
        const buckets = toBuckets(
            [],
            window,
            'minute',
            utc('2017-01-01T10:03:30Z'),
        );
        expect(buckets).toHaveLength(3);
        expect(summarize(buckets).peak).toBeNull();
    });
});
