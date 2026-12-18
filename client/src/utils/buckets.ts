import type { LoginCount } from '../api/stats';
import type { Bucket } from '../components/LoginsChart';
import { type Scale, type Window, shift, startOf } from './period';

/**
 * Every bucket of the window with its number of logins: the API leaves out the periods without
 * logins. Minutes and hours stop before the current, still incomplete, bucket; the larger
 * periods include it.
 */
export const toBuckets = (
    rows: LoginCount[],
    window: Window,
    scale: Scale,
    now = new Date(),
): Bucket[] => {
    const counts = new Map<number, number>();
    rows.forEach((row) =>
        counts.set(
            row.time,
            (counts.get(row.time) ?? 0) + (row.count_user_id ?? 0),
        ),
    );
    const live = scale === 'minute' || scale === 'hour';
    const end = live ? startOf(now, scale) : now;
    const result: Bucket[] = [];
    for (
        let time = window.from;
        time < window.to && (live ? time < end : time <= end);
        time = shift(time, scale, 1)
    ) {
        result.push({
            time: time.getTime(),
            count: counts.get(time.getTime()) ?? 0,
        });
    }
    return result;
};

export type Summary = {
    total: number;
    peak: Bucket | null;
    average: number;
};

export const summarize = (buckets: Bucket[]): Summary => {
    const total = buckets.reduce((sum, b) => sum + b.count, 0);
    const peak = buckets.reduce<Bucket | null>(
        (max, b) => (max === null || b.count > max.count ? b : max),
        null,
    );
    return {
        total,
        peak: peak && peak.count > 0 ? peak : null,
        average: buckets.length ? Math.round(total / buckets.length) : 0,
    };
};
