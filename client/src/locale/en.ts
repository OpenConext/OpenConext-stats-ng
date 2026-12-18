import type { AppTranslation } from './translationType';

const en: AppTranslation = {
    globalVariables: { productName: 'Login statistics' },
    languages: { en: 'English', nl: 'Nederlands' },
    header: {
        switchLanguage: 'Nederlands',
        lightMode: 'Light mode',
        darkMode: 'Dark mode',
        login: 'Log in',
    },
    user: {
        title: 'Your account',
        description:
            'You are logged in. This is what the server knows about you (/api/users/me).',
        notLoggedIn: 'You are not logged in.',
        logout: 'Log out',
        logoutFailed: 'Logging out failed, try again.',
        back: 'Back to the statistics',
        loading: 'Loading your account',
        error: 'Your account could not be loaded.',
        yes: 'yes',
        no: 'no',
    },
    selectPeriod: {
        title: 'Period',
        subtitle: 'Choose a period',
        year: 'Year - last 5 years',
        quarter: 'Quarter - last 4 quarters',
        month: 'Month - last 12 months',
        week: 'Week - last 52 weeks',
        day: 'Day - last 90 days',
        hour: 'Hour - last 7 days',
        minute: 'Minute - last 24 hours',
    },
    stats: {
        title: 'Logins',
        description: 'The number of logins at the services in production.',
        previous: 'Earlier',
        next: 'Later',
        logins: 'Logins',
        periodNames: {
            minute: 'Minute',
            hour: 'Hour',
            day: 'Day',
            week: 'Week',
            month: 'Month',
            quarter: 'Quarter',
            year: 'Year',
        },
        total: 'Total logins',
        overTime: 'Over time',
        range: '{{from}} – {{to}}',
        noResults: 'There are no logins in this period.',
        error: 'The statistics could not be loaded.',
        retry: 'Try again',
        loading: 'Loading the statistics',
        chartSummary:
            '{{title}} from {{from}} to {{to}}: {{total}} logins in total, at most {{peak}} in {{peakLabel}}.',
    },
};

export default en;
