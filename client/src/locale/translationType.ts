import type { Scale } from '../utils/period';

export type AppTranslation = {
    globalVariables: { productName: string };
    languages: { en: string; nl: string };
    header: {
        switchLanguage: string;
        lightMode: string;
        darkMode: string;
        login: string;
    };
    user: {
        title: string;
        description: string;
        notLoggedIn: string;
        logout: string;
        logoutFailed: string;
        back: string;
        loading: string;
        error: string;
        yes: string;
        no: string;
    };
    selectPeriod: Record<Scale, string> & {
        title: string;
        subtitle: string;
    };
    stats: {
        title: string;
        description: string;
        previous: string;
        next: string;
        logins: string;
        periodNames: Record<Scale, string>;
        total: string;
        overTime: string;
        range: string;
        noResults: string;
        error: string;
        retry: string;
        loading: string;
        chartSummary: string;
    };
};
