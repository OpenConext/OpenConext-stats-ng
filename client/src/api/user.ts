import { ApiError } from './stats';

/** The user of /api/users/me: logged in with OpenID Connect, or a guest */
export type User = {
    uid: string;
    display_name?: string;
    guest: boolean;
    supported_language_codes: string;
    product: string;
    manage_url: string;
    local: boolean;
    base_url: string;
    feature_high_scores: boolean;
};

/** Starts the OpenID Connect login of the server, which returns to the statistics page */
export const LOGIN_URL = '/oauth2/authorization/oidcng';

export const fetchMe = async (signal?: AbortSignal): Promise<User> => {
    const response = await fetch('/api/users/me', {
        headers: { Accept: 'application/json' },
        credentials: 'same-origin',
        signal,
    });
    if (!response.ok) {
        throw new ApiError(response.status, response.statusText);
    }
    return (await response.json()) as User;
};

export const logout = async (): Promise<void> => {
    const response = await fetch('/api/users/logout', {
        method: 'DELETE',
        credentials: 'same-origin',
    });
    if (!response.ok) {
        throw new ApiError(response.status, response.statusText);
    }
};
