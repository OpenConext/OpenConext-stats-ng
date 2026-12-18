import type { AppTranslation } from './translationType';

const nl: AppTranslation = {
    globalVariables: { productName: 'Inlogstatistieken' },
    languages: { en: 'English', nl: 'Nederlands' },
    header: {
        switchLanguage: 'English',
        lightMode: 'Lichte modus',
        darkMode: 'Donkere modus',
        login: 'Inloggen',
    },
    user: {
        title: 'Je account',
        description:
            'Je bent ingelogd. Dit weet de server van je (/api/users/me).',
        notLoggedIn: 'Je bent niet ingelogd.',
        logout: 'Uitloggen',
        logoutFailed: 'Uitloggen is mislukt, probeer het opnieuw.',
        back: 'Terug naar de statistieken',
        loading: 'Je account wordt geladen',
        error: 'Je account kon niet worden geladen.',
        yes: 'ja',
        no: 'nee',
    },
    selectPeriod: {
        title: 'Periode',
        subtitle: 'Kies een periode',
        year: 'Jaar - afgelopen 5 jaar',
        quarter: 'Kwartaal - afgelopen 4 kwartalen',
        month: 'Maand - afgelopen 12 maanden',
        week: 'Week - afgelopen 52 weken',
        day: 'Dag - afgelopen 90 dagen',
        hour: 'Uur - afgelopen 7 dagen',
        minute: 'Minuut - afgelopen 24 uur',
    },
    stats: {
        title: 'Logins',
        description: 'Het aantal logins bij de diensten in productie.',
        previous: 'Eerder',
        next: 'Later',
        logins: 'Logins',
        periodNames: {
            minute: 'Minuut',
            hour: 'Uur',
            day: 'Dag',
            week: 'Week',
            month: 'Maand',
            quarter: 'Kwartaal',
            year: 'Jaar',
        },
        total: 'Totaal aantal logins',
        overTime: 'In de tijd',
        range: '{{from}} – {{to}}',
        noResults: 'Er zijn geen logins in deze periode.',
        error: 'De statistieken konden niet worden geladen.',
        retry: 'Opnieuw proberen',
        loading: 'De statistieken worden geladen',
        chartSummary:
            '{{title}} van {{from}} tot {{to}}: in totaal {{total}} logins, maximaal {{peak}} in {{peakLabel}}.',
    },
};

export default nl;
