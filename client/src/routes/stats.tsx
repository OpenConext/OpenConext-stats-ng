import { useEffect, useMemo, useState } from 'react';
import { useSearchParams } from 'react-router';

import {
    CaretLeftIcon,
    CaretRightIcon,
    ChartLineIcon,
} from '@phosphor-icons/react';
import {
    Alert,
    AlertAction,
    AlertDescription,
    Button,
    Empty,
    EmptyDescription,
    EmptyHeader,
    EmptyMedia,
    Spinner,
    Tabs,
    TabsList,
    TabsTrigger,
} from '@surfnet/curve-react';

import { type LoginCount, fetchLoginTimeFrame } from '../api/stats';
import { Header } from '../components/Header';
import { LoginsChart } from '../components/LoginsChart';
import I18n from '../locale/I18n';
import { summarize, toBuckets } from '../utils/buckets';
import {
    SCALES,
    type Scale,
    type Window,
    bucketLabel,
    latestWindow,
    moveWindow,
    windowLabel,
} from '../utils/period';

const DEFAULT_SCALE: Scale = 'minute';

const isScale = (value: string | null): value is Scale =>
    SCALES.includes(value as Scale);

type Result = {
    key: string;
    rows?: LoginCount[];
    error?: boolean;
};

export default function Stats() {
    const [searchParams, setSearchParams] = useSearchParams();
    const periodParam = searchParams.get('period');
    const scale: Scale = isScale(periodParam) ? periodParam : DEFAULT_SCALE;
    // the window belongs to a scale, another scale starts at its most recent window
    const [selected, setSelected] = useState<{ scale: Scale; window: Window }>(
        () => ({ scale, window: latestWindow(scale) }),
    );
    const window =
        selected.scale === scale ? selected.window : latestWindow(scale);
    const [attempt, setAttempt] = useState(0);
    const [result, setResult] = useState<Result | null>(null);

    const latest = latestWindow(scale);
    const atLatest = window.to.getTime() >= latest.to.getTime();
    const key = `${scale}|${window.from.getTime()}|${window.to.getTime()}|${attempt}`;
    const loading = result?.key !== key;

    useEffect(() => {
        const controller = new AbortController();
        const load = async () => {
            try {
                const rows = await fetchLoginTimeFrame(
                    {
                        from: window.from,
                        to: window.to,
                        scale,
                        state: 'prodaccepted',
                    },
                    controller.signal,
                );
                setResult({ key, rows });
            } catch (e) {
                if (!controller.signal.aborted) {
                    console.error(e);
                    setResult({ key, error: true });
                }
            }
        };
        void load();
        return () => controller.abort();
        // the key holds the scale and the window
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [key]);

    const buckets = useMemo(
        () =>
            result?.rows && result.key === key
                ? toBuckets(result.rows, window, scale)
                : [],
        // eslint-disable-next-line react-hooks/exhaustive-deps
        [result, key],
    );
    const summary = summarize(buckets);
    const locale = I18n.locale;
    const numberFormat = new Intl.NumberFormat(locale);
    const compact = new Intl.NumberFormat(locale, {
        notation: 'compact',
        maximumFractionDigits: 1,
    });
    const label = (time: number) => bucketLabel(time, scale, locale);
    const first = buckets.at(0);
    const last = buckets.at(-1);

    const changeScale = (value: Scale) => {
        setSearchParams(
            (params) => {
                params.set('period', value);
                return params;
            },
            { replace: true },
        );
        setSelected({ scale: value, window: latestWindow(value) });
    };

    const move = (direction: -1 | 1) =>
        setSelected({ scale, window: moveWindow(window, scale, direction) });

    const loginsLabel = I18n.t('stats.logins');

    let content;
    if (loading) {
        content = (
            <div className="chart centered">
                <Spinner aria-label={I18n.t('stats.loading')} />
            </div>
        );
    } else if (result?.error) {
        content = (
            <Alert variant="danger">
                <AlertDescription>{I18n.t('stats.error')}</AlertDescription>
                <AlertAction>
                    <Button
                        variant="outline"
                        size="sm"
                        onClick={() => setAttempt((a) => a + 1)}
                    >
                        {I18n.t('stats.retry')}
                    </Button>
                </AlertAction>
            </Alert>
        );
    } else if (summary.total === 0) {
        content = (
            <Empty appearance="muted" className="chart">
                <EmptyHeader>
                    <EmptyMedia variant="icon">
                        <ChartLineIcon aria-hidden="true" />
                    </EmptyMedia>
                    <EmptyDescription>
                        {I18n.t('stats.noResults')}
                    </EmptyDescription>
                </EmptyHeader>
            </Empty>
        );
    } else {
        content = (
            <LoginsChart
                buckets={buckets}
                scale={scale}
                summary={I18n.t('stats.chartSummary', {
                    title: I18n.t(`selectPeriod.${scale}`),
                    from: first ? label(first.time) : '',
                    to: last ? label(last.time) : '',
                    total: numberFormat.format(summary.total),
                    peak: numberFormat.format(summary.peak?.count ?? 0),
                    peakLabel: summary.peak ? label(summary.peak.time) : '',
                })}
            />
        );
    }

    return (
        <>
            <Header />
            <main className="page">
                <h1 className="sr-only">{I18n.t('stats.title')}</h1>
                <div className="toolbar">
                    <section
                        className="cardy total"
                        aria-live="polite"
                        aria-label={I18n.t('stats.total')}
                    >
                        <span
                            className="total-value"
                            title={
                                loading
                                    ? undefined
                                    : numberFormat.format(summary.total)
                            }
                        >
                            {loading ? '—' : compact.format(summary.total)}
                        </span>
                        <span className="total-label">{loginsLabel}</span>
                        <span className="dot" aria-hidden="true" />
                    </section>

                    <section
                        className="period-menu"
                        aria-labelledby="period-title"
                    >
                        <h2 id="period-title" className="period-title">
                            {I18n.t('selectPeriod.title')}
                        </h2>
                        <div className="period-options">
                            <Tabs
                                value={scale}
                                onValueChange={(value: string) => {
                                    if (isScale(value)) {
                                        changeScale(value);
                                    }
                                }}
                                className="segmented-control"
                            >
                                <TabsList
                                    aria-label={I18n.t('selectPeriod.subtitle')}
                                >
                                    {SCALES.map((s) => (
                                        <TabsTrigger
                                            key={s}
                                            value={s}
                                            title={I18n.t(`selectPeriod.${s}`)}
                                            data-testid={`period-${s}`}
                                        >
                                            {I18n.t(`stats.periodNames.${s}`)}
                                        </TabsTrigger>
                                    ))}
                                </TabsList>
                            </Tabs>
                            <div className="period-picker">
                                <Button
                                    variant="ghost"
                                    size="icon"
                                    aria-label={I18n.t('stats.previous')}
                                    onClick={() => move(-1)}
                                >
                                    <CaretLeftIcon aria-hidden="true" />
                                </Button>
                                <span
                                    className="period-value"
                                    aria-live="polite"
                                >
                                    {windowLabel(window, scale, locale)}
                                </span>
                                <Button
                                    variant="ghost"
                                    size="icon"
                                    aria-label={I18n.t('stats.next')}
                                    onClick={() => move(1)}
                                    disabled={atLatest}
                                >
                                    <CaretRightIcon aria-hidden="true" />
                                </Button>
                            </div>
                        </div>
                    </section>
                </div>

                <section
                    className="cardy chart-section"
                    aria-labelledby="chart-title"
                >
                    <div className="chart-header">
                        <h2 id="chart-title">{I18n.t('stats.overTime')}</h2>
                        <span className="legend-item">
                            <span className="dot small" aria-hidden="true" />
                            {loginsLabel}
                        </span>
                        <span className="chart-period">
                            {I18n.t(`selectPeriod.${scale}`)}
                            {first && last
                                ? ` · ${I18n.t('stats.range', {
                                      from: label(first.time),
                                      to: label(last.time),
                                  })}`
                                : ''}
                        </span>
                    </div>
                    {content}
                </section>
            </main>
        </>
    );
}
