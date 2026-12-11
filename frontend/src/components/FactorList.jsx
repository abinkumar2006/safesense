import { Activity, Building2, Clock, Construction, Lightbulb, MapPin, Siren, Users } from 'lucide-react';

const ICONS = {
  LOCATION: MapPin,
  TIME: Clock,
  LIGHTING: Lightbulb,
  CROWD: Users,
  INCIDENTS: Activity,
  INFRASTRUCTURE: Construction,
  EMERGENCY: Siren,
  COMMUNITY: Building2,
};

const TONE = {
  positive: { bar: 'bg-safe-500', text: 'text-safe-700' },
  neutral: { bar: 'bg-caution-500', text: 'text-caution-700' },
  negative: { bar: 'bg-danger-500', text: 'text-danger-700' },
};

/** Ranked factor explanation: why a location got its score. */
export default function FactorList({ factors = [], limit, compact = false }) {
  const list = limit ? factors.slice(0, limit) : factors;
  return (
    <ul className={compact ? 'space-y-2' : 'space-y-3'} aria-label="Score factors, most important first">
      {list.map((f) => {
        const Icon = ICONS[f.key] || MapPin;
        const tone = TONE[f.tone] || TONE.neutral;
        const impact = f.impact > 0 ? `+${f.impact.toFixed(1)}` : f.impact.toFixed(1);
        return (
          <li key={f.key} className="flex items-start gap-3">
            <span className="mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-navy-50 text-navy-600">
              <Icon className="h-4 w-4" aria-hidden="true" />
            </span>
            <div className="min-w-0 flex-1">
              <div className="flex items-baseline justify-between gap-2">
                <p className="text-sm font-medium text-navy-900">{f.label}</p>
                <span className={`text-xs font-semibold tabular-nums ${tone.text}`} title="Points relative to a neutral baseline">
                  {impact} pts
                </span>
              </div>
              <div className="mt-1 h-1.5 w-full overflow-hidden rounded-full bg-navy-100" aria-hidden="true">
                <div className={`h-full rounded-full ${tone.bar}`} style={{ width: `${f.subScore}%` }} />
              </div>
              {!compact && <p className="mt-1 text-xs text-navy-500">{f.text}</p>}
            </div>
          </li>
        );
      })}
    </ul>
  );
}
