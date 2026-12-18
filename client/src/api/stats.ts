import type { Scale } from '../utils/period';

export class ApiError extends Error {
    status: number;

    constructor(status: number, message: string) {
        super(message);
        this.status = status;
    }
}

/** One bucket of logins; time in milliseconds since the epoch (epoch=ms) */
export type LoginCount = {
    time: number;
    count_user_id?: number;
    distinct_count_user_id?: number;
};

export type ProviderState = 'all' | 'prodaccepted' | 'testaccepted';

export type LoginTimeFrameQuery = {
    from: Date;
    to: Date;
    scale: Scale;
    state: ProviderState;
};

const seconds = (date: Date) => Math.floor(date.getTime() / 1000).toString();

/**
 * The public logins per time frame, the API of the old statistics server. Unique users are not
 * shown on the public page. The API answers ["no_results"] when there are no logins.
 */
export const fetchLoginTimeFrame = async (
    { from, to, scale, state }: LoginTimeFrameQuery,
    signal?: AbortSignal,
): Promise<LoginCount[]> => {
    const params = new URLSearchParams({
        from: seconds(from),
        to: seconds(to),
        scale,
        include_unique: 'false',
        epoch: 'ms',
        state,
    });
    const response = await fetch(
        `/api/stats/public/login_time_frame?${params.toString()}`,
        {
            headers: { Accept: 'application/json' },
            credentials: 'same-origin',
            signal,
        },
    );
    if (!response.ok) {
        throw new ApiError(response.status, response.statusText);
    }
    const body = (await response.json()) as (LoginCount | 'no_results')[];
    return body.filter((row): row is LoginCount => row !== 'no_results');
};
