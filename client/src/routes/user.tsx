import { useState } from 'react';
import { Link } from 'react-router';

import {
    ArrowLeftIcon,
    SignInIcon,
    SignOutIcon,
    UserCircleIcon,
} from '@phosphor-icons/react';
import {
    Alert,
    AlertDescription,
    Button,
    CurvePageHeader,
    CurvePageHeaderContent,
    CurvePageHeaderDescription,
    CurvePageHeaderTitle,
    Empty,
    EmptyDescription,
    EmptyHeader,
    EmptyMedia,
    Spinner,
} from '@surfnet/curve-react';

import { LOGIN_URL, type User, logout } from '../api/user';
import { Header } from '../components/Header';
import I18n from '../locale/I18n';
import { useMe } from '../store/user';

const value = (field: unknown) =>
    typeof field === 'boolean'
        ? I18n.t(field ? 'user.yes' : 'user.no')
        : String(field ?? '');

/** A page for logged in users: the user of /api/users/me */
export default function UserPage() {
    const me = useMe();
    const [loggingOut, setLoggingOut] = useState(false);
    const [logoutFailed, setLogoutFailed] = useState(false);

    const onLogout = async () => {
        setLoggingOut(true);
        try {
            await logout();
            window.location.assign('/');
        } catch (e) {
            console.error(e);
            setLogoutFailed(true);
            setLoggingOut(false);
        }
    };

    let content;
    if (me === undefined) {
        content = (
            <div className="centered">
                <Spinner aria-label={I18n.t('user.loading')} />
            </div>
        );
    } else if (me === null) {
        content = (
            <Alert variant="danger">
                <AlertDescription>{I18n.t('user.error')}</AlertDescription>
            </Alert>
        );
    } else if (me.guest) {
        content = (
            <Empty appearance="muted">
                <EmptyHeader>
                    <EmptyMedia variant="icon">
                        <UserCircleIcon aria-hidden="true" />
                    </EmptyMedia>
                    <EmptyDescription>
                        {I18n.t('user.notLoggedIn')}
                    </EmptyDescription>
                </EmptyHeader>
                <Button nativeButton={false} render={<a href={LOGIN_URL} />}>
                    <SignInIcon aria-hidden="true" />
                    {I18n.t('header.login')}
                </Button>
            </Empty>
        );
    } else {
        content = (
            <section className="cardy user-card" aria-labelledby="user-name">
                <div className="user-heading">
                    <UserCircleIcon
                        aria-hidden="true"
                        size={40}
                        weight="duotone"
                    />
                    <h2 id="user-name">{me.display_name ?? me.uid}</h2>
                </div>
                <dl className="user-fields">
                    {(Object.keys(me) as (keyof User)[]).map((key) => (
                        <div key={key} className="user-field">
                            <dt>{key}</dt>
                            <dd>{value(me[key])}</dd>
                        </div>
                    ))}
                </dl>
                {logoutFailed && (
                    <Alert variant="danger">
                        <AlertDescription>
                            {I18n.t('user.logoutFailed')}
                        </AlertDescription>
                    </Alert>
                )}
                <div className="user-actions">
                    <Button
                        variant="outline"
                        onClick={() => void onLogout()}
                        disabled={loggingOut}
                        data-testid="logout"
                    >
                        <SignOutIcon aria-hidden="true" />
                        {I18n.t('user.logout')}
                    </Button>
                </div>
            </section>
        );
    }

    return (
        <>
            <Header />
            <main className="page">
                <CurvePageHeader>
                    <CurvePageHeaderContent>
                        <CurvePageHeaderTitle>
                            {I18n.t('user.title')}
                        </CurvePageHeaderTitle>
                        <CurvePageHeaderDescription>
                            {I18n.t('user.description')}
                        </CurvePageHeaderDescription>
                    </CurvePageHeaderContent>
                </CurvePageHeader>
                {content}
                <Link to="/" className="back-link">
                    <ArrowLeftIcon aria-hidden="true" />
                    {I18n.t('user.back')}
                </Link>
            </main>
        </>
    );
}
