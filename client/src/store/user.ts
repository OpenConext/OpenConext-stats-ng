import { useEffect, useState } from 'react';

import { type User, fetchMe } from '../api/user';

/** The user: undefined while loading, null when /api/users/me failed */
export const useMe = (): User | null | undefined => {
    const [me, setMe] = useState<User | null | undefined>(undefined);

    useEffect(() => {
        const controller = new AbortController();
        const load = async () => {
            try {
                setMe(await fetchMe(controller.signal));
            } catch (e) {
                if (!controller.signal.aborted) {
                    console.error(e);
                    setMe(null);
                }
            }
        };
        void load();
        return () => controller.abort();
    }, []);

    return me;
};
