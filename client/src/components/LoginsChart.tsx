import { useMemo } from 'react';
import { Line } from 'react-chartjs-2';

import {
    CategoryScale,
    Chart as ChartJS,
    type ChartOptions,
    Filler,
    LineElement,
    LinearScale,
    PointElement,
    type ScriptableContext,
    Tooltip,
} from 'chart.js';

import I18n from '../locale/I18n';
import { useTheme } from '../store/theme';
import { type Scale, bucketLabel, tickLabel } from '../utils/period';

ChartJS.register(
    CategoryScale,
    Filler,
    LineElement,
    LinearScale,
    PointElement,
    Tooltip,
);

export type Bucket = { time: number; count: number };

type Props = {
    buckets: Bucket[];
    scale: Scale;
    summary: string;
};

/** Many points: a thin line without dots */
const DENSE: Scale[] = ['minute', 'hour', 'day'];

const MAX_TICKS: Partial<Record<Scale, number>> = {
    minute: 16,
    hour: 14,
    week: 13,
};

// the colors of the curve design tokens, they differ per theme
const cssVariable = (name: string, fallback: string) => {
    if (typeof document === 'undefined') {
        return fallback;
    }
    const value = getComputedStyle(document.documentElement)
        .getPropertyValue(name)
        .trim();
    return value || fallback;
};

const rgb = (hex: string) => {
    const value = hex.replace('#', '');
    const full =
        value.length === 3
            ? [...value].map((c) => c + c).join('')
            : value.slice(0, 6);
    return [0, 2, 4].map((i) => parseInt(full.substring(i, i + 2), 16));
};

/** From the line color at the top of the chart to transparent at the bottom */
const areaGradient =
    (color: string) => (context: ScriptableContext<'line'>) => {
        const { chart } = context;
        if (!chart.chartArea) {
            return 'transparent';
        }
        const [r, g, b] = rgb(color);
        const gradient = chart.ctx.createLinearGradient(
            0,
            chart.chartArea.top,
            0,
            chart.chartArea.bottom,
        );
        gradient.addColorStop(0, `rgba(${r}, ${g}, ${b}, 0.35)`);
        gradient.addColorStop(1, `rgba(${r}, ${g}, ${b}, 0)`);
        return gradient;
    };

const reducedMotion = () =>
    typeof window !== 'undefined' &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches;

/** The logins over time, a line with the area below it filled */
export const LoginsChart = ({ buckets, scale, summary }: Props) => {
    const theme = useTheme();
    const locale = I18n.locale;
    const dense = DENSE.includes(scale);

    const colors = useMemo(
        () => ({
            // theme is a dependency on purpose: the variables change with it
            theme,
            series: cssVariable('--bg-info-hover', '#053eaa'),
            text: cssVariable('--fg-subtle', '#525252'),
            // faint, as in access
            grid:
                theme === 'dark'
                    ? 'rgba(255, 255, 255, 0.08)'
                    : 'rgba(0, 0, 0, 0.06)',
        }),
        [theme],
    );

    const data = useMemo(
        () => ({
            labels: buckets.map((b) => bucketLabel(b.time, scale, locale)),
            datasets: [
                {
                    label: I18n.t('stats.logins'),
                    data: buckets.map((b) => b.count),
                    borderColor: colors.series,
                    backgroundColor: areaGradient(colors.series),
                    pointBackgroundColor: colors.series,
                    fill: true,
                    pointRadius: dense ? 0 : 5,
                    pointHoverRadius: dense ? 4 : 7,
                    tension: dense ? 0.2 : 0.4,
                    borderWidth: dense ? 1.5 : 1,
                },
            ],
        }),
        [buckets, scale, locale, colors, dense],
    );

    const options = useMemo(() => {
        const numberFormat = new Intl.NumberFormat(locale);
        const compact = new Intl.NumberFormat(locale, {
            notation: 'compact',
            maximumFractionDigits: 1,
        });
        const result: ChartOptions<'line'> = {
            responsive: true,
            maintainAspectRatio: false,
            animation: reducedMotion() ? false : { duration: 300 },
            interaction: { mode: 'index', intersect: false },
            plugins: {
                legend: { display: false },
                tooltip: {
                    callbacks: {
                        label: (item) =>
                            `${I18n.t('stats.logins')}: ${numberFormat.format(item.parsed.y ?? 0)}`,
                    },
                },
            },
            scales: {
                x: {
                    grid: { color: colors.grid },
                    ticks: {
                        color: colors.text,
                        font: { size: 12 },
                        autoSkip: true,
                        maxTicksLimit: MAX_TICKS[scale] ?? 12,
                        maxRotation: 0,
                        // the tooltip has the full label
                        callback: (_, index) =>
                            buckets[index]
                                ? tickLabel(buckets[index].time, scale, locale)
                                : '',
                    },
                },
                y: {
                    beginAtZero: true,
                    grid: { color: colors.grid },
                    ticks: {
                        color: colors.text,
                        font: { size: 12 },
                        precision: 0,
                        callback: (value) => compact.format(Number(value)),
                    },
                },
            },
        };
        return result;
    }, [buckets, colors, locale, scale]);

    return (
        <div className="chart" role="img" aria-label={summary}>
            <Line data={data} options={options} />
        </div>
    );
};
