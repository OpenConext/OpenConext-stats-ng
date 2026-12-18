export type Scale =
    'minute' | 'hour' | 'day' | 'week' | 'month' | 'quarter' | 'year';

export const SCALES: Scale[] = [
    'minute',
    'hour',
    'day',
    'week',
    'month',
    'quarter',
    'year',
];

/** The number of buckets the chart shows per scale, as the old GUI did */
export const BUCKETS: Record<Scale, number> = {
    minute: 24 * 60,
    hour: 24 * 7,
    day: 90,
    week: 52,
    month: 12,
    quarter: 4,
    year: 5,
};

export type Window = { from: Date; to: Date };

/**
 * The start of the bucket the date is in. The server buckets in UTC; weeks start on Monday
 * (ISO weeks), quarters in January, April, July and October.
 */
export const startOf = (date: Date, scale: Scale): Date => {
    const d = new Date(date.getTime());
    switch (scale) {
        case 'minute':
            d.setUTCSeconds(0, 0);
            return d;
        case 'hour':
            d.setUTCMinutes(0, 0, 0);
            return d;
        case 'day':
            d.setUTCHours(0, 0, 0, 0);
            return d;
        case 'week': {
            d.setUTCHours(0, 0, 0, 0);
            const daysSinceMonday = (d.getUTCDay() + 6) % 7;
            d.setUTCDate(d.getUTCDate() - daysSinceMonday);
            return d;
        }
        case 'month':
            return new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth(), 1));
        case 'quarter':
            return new Date(
                Date.UTC(
                    d.getUTCFullYear(),
                    Math.floor(d.getUTCMonth() / 3) * 3,
                    1,
                ),
            );
        case 'year':
            return new Date(Date.UTC(d.getUTCFullYear(), 0, 1));
    }
};

/** The date moved by a number of buckets */
export const shift = (date: Date, scale: Scale, buckets: number): Date => {
    const d = new Date(date.getTime());
    switch (scale) {
        case 'minute':
            d.setUTCMinutes(d.getUTCMinutes() + buckets);
            return d;
        case 'hour':
            d.setUTCHours(d.getUTCHours() + buckets);
            return d;
        case 'day':
            d.setUTCDate(d.getUTCDate() + buckets);
            return d;
        case 'week':
            d.setUTCDate(d.getUTCDate() + buckets * 7);
            return d;
        case 'month':
            d.setUTCMonth(d.getUTCMonth() + buckets);
            return d;
        case 'quarter':
            d.setUTCMonth(d.getUTCMonth() + buckets * 3);
            return d;
        case 'year':
            d.setUTCFullYear(d.getUTCFullYear() + buckets);
            return d;
    }
};

/** The most recent window of a scale: up to and including the current bucket */
export const latestWindow = (scale: Scale, now = new Date()): Window => {
    const to = shift(startOf(now, scale), scale, 1);
    return { from: shift(to, scale, -BUCKETS[scale]), to };
};

/** The window before or after (direction -1 or 1) the given one */
export const moveWindow = (
    window: Window,
    scale: Scale,
    direction: -1 | 1,
): Window => ({
    from: shift(window.from, scale, direction * BUCKETS[scale]),
    to: shift(window.to, scale, direction * BUCKETS[scale]),
});

/** The ISO week number of a (UTC) date */
export const isoWeek = (date: Date): { year: number; week: number } => {
    const d = new Date(
        Date.UTC(date.getUTCFullYear(), date.getUTCMonth(), date.getUTCDate()),
    );
    // the Thursday of the week decides the year
    d.setUTCDate(d.getUTCDate() + 3 - ((d.getUTCDay() + 6) % 7));
    const firstThursday = new Date(Date.UTC(d.getUTCFullYear(), 0, 4));
    const week =
        1 +
        Math.round(
            ((d.getTime() - firstThursday.getTime()) / 86_400_000 -
                3 +
                ((firstThursday.getUTCDay() + 6) % 7)) /
                7,
        );
    return { year: d.getUTCFullYear(), week };
};

/**
 * The label of a bucket. Minutes and hours in the local time of the browser, the larger buckets
 * in UTC, the time zone of the buckets of the server.
 */
export const bucketLabel = (time: number, scale: Scale, locale: string) => {
    const date = new Date(time);
    switch (scale) {
        case 'minute':
        case 'hour':
            return new Intl.DateTimeFormat(locale, {
                month: 'short',
                day: 'numeric',
                hour: '2-digit',
                minute: '2-digit',
            }).format(date);
        case 'day':
            return new Intl.DateTimeFormat(locale, {
                year: 'numeric',
                month: 'short',
                day: 'numeric',
                timeZone: 'UTC',
            }).format(date);
        case 'week': {
            const { year, week } = isoWeek(date);
            return `W${week} ${year}`;
        }
        case 'month':
            return new Intl.DateTimeFormat(locale, {
                year: 'numeric',
                month: 'short',
                timeZone: 'UTC',
            }).format(date);
        case 'quarter':
            return `Q${Math.floor(date.getUTCMonth() / 3) + 1} ${date.getUTCFullYear()}`;
        case 'year':
            return `${date.getUTCFullYear()}`;
    }
};

const WINDOW_FORMATS: Record<Scale, Intl.DateTimeFormatOptions> = {
    minute: { day: 'numeric', month: 'short' },
    hour: { day: 'numeric', month: 'short' },
    day: { day: 'numeric', month: 'short', year: 'numeric' },
    week: { month: 'short', year: 'numeric' },
    month: { month: 'short', year: 'numeric' },
    quarter: { month: 'short', year: 'numeric' },
    year: { year: 'numeric' },
};

/** The window in short, e.g. "Jan – Dec 2026", for the period picker */
export const windowLabel = (window: Window, scale: Scale, locale: string) => {
    const live = scale === 'minute' || scale === 'hour';
    const format = new Intl.DateTimeFormat(locale, {
        ...WINDOW_FORMATS[scale],
        // minutes and hours are shown in local time, the larger buckets in UTC
        ...(live ? {} : { timeZone: 'UTC' }),
    });
    return format.formatRange(window.from, new Date(window.to.getTime() - 1));
};

/** A short label for the axis: the time of minutes, the weekday and time of hours */
export const tickLabel = (time: number, scale: Scale, locale: string) => {
    const date = new Date(time);
    switch (scale) {
        case 'minute':
            return new Intl.DateTimeFormat(locale, {
                hour: '2-digit',
                minute: '2-digit',
            }).format(date);
        case 'hour':
            return new Intl.DateTimeFormat(locale, {
                weekday: 'short',
                hour: '2-digit',
                minute: '2-digit',
            }).format(date);
        default:
            return bucketLabel(time, scale, locale);
    }
};
