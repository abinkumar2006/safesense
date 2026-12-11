/** Shield logo + wordmark. */
export function ShieldMark({ className = 'h-8 w-8' }) {
  return (
    <svg viewBox="0 0 64 64" className={className} aria-hidden="true">
      <path d="M32 4 8 13v17c0 15.5 10.2 26.6 24 30 13.8-3.4 24-14.5 24-30V13L32 4z" fill="#13203d" />
      <path d="M32 10 14 17v13c0 12.2 7.7 21 18 24 10.3-3 18-11.8 18-24V17L32 10z" fill="#13a398" />
      <path d="m24 32 6 6 11-12" fill="none" stroke="#fff" strokeWidth="5" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

export default function Logo({ light = false, className = '', compact = false }) {
  return (
    <span className={`inline-flex items-center gap-2 ${className}`}>
      <ShieldMark className="h-8 w-8 shrink-0" />
      {!compact && (
        <span className={`text-lg font-bold tracking-tight ${light ? 'text-white' : 'text-navy-900'}`}>
          SAFE <span className="text-teal-500">SENSE</span>
        </span>
      )}
    </span>
  );
}
