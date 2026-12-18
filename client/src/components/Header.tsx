import { Link } from 'react-router';

import {
    GlobeIcon,
    MoonIcon,
    SignInIcon,
    SunIcon,
    UserCircleIcon,
} from '@phosphor-icons/react';
import { Button } from '@surfnet/curve-react';

import { LOGIN_URL } from '../api/user';
import I18n, { AVAILABLE_LANGUAGES, switchLocale } from '../locale/I18n';
import { type Theme, setTheme, useTheme } from '../store/theme';
import { useMe } from '../store/user';
import { Logo } from './Logo';

export const Header = () => {
    const theme = useTheme();
    const me = useMe();
    const otherTheme: Theme = theme === 'dark' ? 'light' : 'dark';
    // the button offers the language that is not active yet
    const otherLanguage =
        AVAILABLE_LANGUAGES.find((lang) => lang !== I18n.locale) ?? 'en';

    return (
        <header className="header-bar">
            <div className="header">
                <Link to="/" className="header-logo">
                    <Logo />
                </Link>
                <div className="header-actions">
                    <Button
                        variant="ghost"
                        lang={otherLanguage}
                        onClick={() => {
                            switchLocale(otherLanguage);
                            window.location.reload();
                        }}
                    >
                        <GlobeIcon aria-hidden="true" />
                        {I18n.t('header.switchLanguage')}
                    </Button>
                    <Button
                        variant="ghost"
                        size="icon"
                        aria-label={I18n.t(`header.${otherTheme}Mode`)}
                        title={I18n.t(`header.${otherTheme}Mode`)}
                        onClick={() => setTheme(otherTheme)}
                    >
                        {otherTheme === 'dark' ? (
                            <MoonIcon aria-hidden="true" />
                        ) : (
                            <SunIcon aria-hidden="true" />
                        )}
                    </Button>
                    {me?.guest && (
                        <Button
                            variant="outline"
                            nativeButton={false}
                            // a navigation to the server, which redirects to the OIDC provider
                            render={<a href={LOGIN_URL} />}
                            data-testid="login"
                        >
                            <SignInIcon aria-hidden="true" />
                            {I18n.t('header.login')}
                        </Button>
                    )}
                    {me && !me.guest && (
                        <Button
                            variant="ghost"
                            nativeButton={false}
                            render={<Link to="/user" />}
                        >
                            <UserCircleIcon aria-hidden="true" />
                            {me.display_name ?? me.uid}
                        </Button>
                    )}
                </div>
            </div>
        </header>
    );
};
