import { bandOf } from '../../utils/score.js';

/** Semicircular 0-100 gauge coloured by safety band. */
export default function ScoreGauge({ score, size = 160, label = true, className = '' }) {
  const band = bandOf(score);
  const stroke = Math.max(10, size * 0.085);
  const r = (size - stroke) / 2;
  const cx = size / 2;
  const cy = size / 2;
  const circumference = Math.PI * r;
  const pct = score == null ? 0 : Math.max(0, Math.min(100, score)) / 100;
  const height = size / 2 + stroke;

  return (
    <div className={`relative inline-flex flex-col items-center ${className}`} style={{ width: size }}>
      <svg width={size} height={height} viewBox={`0 0 ${size} ${height}`} role="img" aria-label={score == null ? 'Safety score loading' : `Safety score ${score} out of 100, ${band.label}`}>
        <path
          d={`M ${stroke / 2} ${cy} A ${r} ${r} 0 0 1 ${size - stroke / 2} ${cy}`}
          fill="none"
          stroke="#e2e9f5"
          strokeWidth={stroke}
          strokeLinecap="round"
        />
        <path
          d={`M ${stroke / 2} ${cy} A ${r} ${r} 0 0 1 ${size - stroke / 2} ${cy}`}
          fill="none"
          stroke={band.hex}
          strokeWidth={stroke}
          strokeLinecap="round"
          strokeDasharray={`${circumference} ${circumference}`}
          strokeDashoffset={circumference * (1 - pct)}
          style={{ transition: 'stroke-dashoffset 0.8s ease, stroke 0.3s ease' }}
        />
      </svg>
      <div className="absolute inset-x-0 flex flex-col items-center" style={{ top: size * 0.2 }}>
        <span className="font-bold leading-none text-navy-900" style={{ fontSize: size * 0.27 }}>
          {score ?? '–'}
        </span>
        <span className="text-[11px] font-medium text-navy-400">/ 100</span>
      </div>
      {label && <span className={`-mt-1 text-sm font-semibold ${band.text}`}>{band.label}</span>}
    </div>
  );
}

/** Small round score pill. */
export function ScorePill({ score, className = '' }) {
  const band = bandOf(score);
  return (
    <span
      className={`inline-flex h-9 min-w-[2.25rem] items-center justify-center rounded-full px-2 text-sm font-bold text-white ${className}`}
      style={{ backgroundColor: band.hex }}
      aria-label={`Score ${score}, ${band.label}`}
    >
      {score ?? '–'}
    </span>
  );
}
