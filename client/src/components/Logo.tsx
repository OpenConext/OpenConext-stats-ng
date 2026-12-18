// The logo of access (its icons/logo2.svg) with a chart instead of the key and "Stats"
// instead of "Access". Inline, so the wordmark uses the font of the page and the dark
// mode can recolour the black block.

// the "chart-line-up" icon of Phosphor (bold weight), in its 256 x 256 grid
const CHART_LINE_UP =
    'M236,208a12,12,0,0,1-12,12H32a12,12,0,0,1-12-12V48a12,12,0,0,1,24,0v99l43.51-43.52a12,12,0,0,1,17,0L128,127l43-43H160a12,12,0,0,1,0-24h40a12,12,0,0,1,12,12v40a12,12,0,0,1-24,0V101l-51.51,51.52a12,12,0,0,1-17,0L96,129,44,181v15H224A12,12,0,0,1,236,208Z';

// the icon is 24 units wide, centred in the diamond at (27.82, 27.82)
const ICON_SIZE = 24;
const ICON_SCALE = ICON_SIZE / 256;
const ICON_OFFSET = 27.82 - ICON_SIZE / 2;

export const Logo = () => (
    <svg
        className="logo"
        width="161"
        height="56"
        viewBox="0 0 161 56"
        fill="none"
        xmlns="http://www.w3.org/2000/svg"
        role="img"
        aria-label="Stats"
    >
        <path
            fillRule="evenodd"
            clipRule="evenodd"
            d="M153.431 36.2091C157.61 36.2091 161 39.5668 161 43.7098V48.501C161 52.6431 157.61 56.0001 153.431 56.0001H139.134C134.955 56.0001 131.567 52.6431 131.567 48.501V45.5419C131.567 40.3881 127.35 36.2091 122.149 36.2091H96.4175C91.2165 36.2091 87 32.031 87 26.8755V9.33358C87 4.17814 91.2165 0 96.4175 0H122.149C127.35 0 131.567 4.17814 131.567 9.33358V26.8755C131.567 32.031 135.783 36.2091 140.985 36.2091H153.431Z"
            fill="#B8F8DC"
        />
        <rect className="logo-block" y="8" width="123" height="40" rx="8" />
        <rect
            x="11.7466"
            y="27.8164"
            width="22.7273"
            height="22.7273"
            rx="5.90909"
            transform="rotate(-45 11.7466 27.8164)"
            stroke="#00D37F"
            strokeWidth="2.72727"
        />
        {/* the outline in the colour of the block lets the chart break through the
            diamond, as the key did */}
        <path
            className="logo-icon"
            d={CHART_LINE_UP}
            transform={`translate(${ICON_OFFSET} ${ICON_OFFSET}) scale(${ICON_SCALE})`}
            fill="#B8F8DC"
            strokeWidth={2.27 / ICON_SCALE}
            strokeLinejoin="round"
            paintOrder="stroke"
        />
        <text x="52" y="33" className="logo-text">
            Stats
        </text>
    </svg>
);
