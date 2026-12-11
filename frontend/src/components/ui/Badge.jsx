const TONES = {
  neutral: 'bg-navy-50 text-navy-700 border-navy-200',
  info: 'bg-teal-50 text-teal-800 border-teal-200',
  success: 'bg-safe-50 text-safe-700 border-safe-500/30',
  warning: 'bg-caution-50 text-caution-700 border-caution-500/30',
  danger: 'bg-danger-50 text-danger-700 border-danger-500/30',
  navy: 'bg-navy-900 text-white border-navy-900',
};

export default function Badge({ tone = 'neutral', icon: Icon, className = '', children }) {
  return (
    <span className={`inline-flex items-center gap-1 whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-medium ${TONES[tone] || TONES.neutral} ${className}`}>
      {Icon && <Icon className="h-3 w-3" aria-hidden="true" />}
      {children}
    </span>
  );
}

/** Badge coloured by safety band key (SAFE / CAUTION / HIGH_RISK). */
export function BandBadge({ band, children }) {
  const tone = band === 'SAFE' ? 'success' : band === 'CAUTION' ? 'warning' : band === 'HIGH_RISK' ? 'danger' : 'neutral';
  return <Badge tone={tone}>{children}</Badge>;
}
