import { Links, Meta, Outlet, Scripts, ScrollRestoration } from 'react-router';

import { Spinner } from '@surfnet/curve-react';
import '@surfnet/curve-react/styles.css';

import './index.scss';
import I18n from './locale/I18n';
import { applyTheme, getTheme } from './store/theme';

if (typeof document !== 'undefined') {
    applyTheme(getTheme());
}

export function Layout({ children }: { children: React.ReactNode }) {
    return (
        <html lang={I18n.locale}>
            <head>
                <meta charSet="utf-8" />
                <meta
                    name="viewport"
                    content="width=device-width, initial-scale=1"
                />
                <link rel="icon" href="/favicon.ico" />
                <title>{I18n.t('globalVariables.productName')}</title>
                <Meta />
                <Links />
            </head>
            <body>
                {children}
                <ScrollRestoration />
                <Scripts />
            </body>
        </html>
    );
}

export function HydrateFallback() {
    return (
        <div className="centered">
            <Spinner aria-label={I18n.t('stats.loading')} />
        </div>
    );
}

export default function Root() {
    return <Outlet />;
}
