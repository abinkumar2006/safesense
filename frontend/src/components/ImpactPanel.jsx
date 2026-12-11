import { ArrowRight, TrendingUp } from 'lucide-react';
import { bandOf } from '../utils/score.js';
import { formatDate } from '../utils/format.js';

/** Prominent before → after safety improvement for one intervention. */
export default function ImpactPanel({ impact, summary, compact = false }) {
  if (!impact) return null;
  const before = bandOf(impact.beforeScore);
  const after = bandOf(impact.afterScore);
  const gain = impact.afterScore - impact.beforeScore;
  return (
    <div className="relative overflow-hidden rounded-3xl bg-gradient-to-br from-navy-900 via-navy-900 to-teal-800 p-5 text-white shadow-lift sm:p-6">
      <div className="absolute -right-16 -top-16 h-56 w-56 rounded-full bg-teal-400/20 blur-2xl" aria-hidden="true" />
      <div className="relative">
        <p className="flex items-center gap-2 text-xs font-semibold uppercase tracking-widest text-teal-200">
          <TrendingUp className="h-4 w-4" aria-hidden="true" /> Safety improvement · measured, not assumed
        </p>
        <h2 className="mt-2 text-lg font-semibold sm:text-xl">{impact.title}</h2>
        <div className="mt-4 flex flex-wrap items-center gap-4 sm:gap-6">
          <div className="text-center">
            <p className="text-xs text-navy-200">Before</p>
            <p className="text-5xl font-bold tabular-nums sm:text-6xl" style={{ color: '#fca5a5' }}>{impact.beforeScore}</p>
            <p className="text-xs font-medium text-navy-200">{before.label}</p>
          </div>
          <ArrowRight className="h-8 w-8 text-teal-300" aria-hidden="true" />
          <div className="text-center">
            <p className="text-xs text-navy-200">After</p>
            <p className="text-5xl font-bold tabular-nums text-teal-300 sm:text-6xl">{impact.afterScore}</p>
            <p className="text-xs font-medium text-navy-200">{after.label}</p>
          </div>
          <div className="rounded-2xl bg-white/10 px-4 py-3">
            <p className="text-3xl font-bold text-white">{gain >= 0 ? `+${gain}` : gain}</p>
            <p className="text-xs text-navy-200">points at {String(impact.scoreHour).padStart(2, '0')}:00</p>
          </div>
        </div>
        {!compact && (
          <>
            <p className="mt-4 text-sm text-navy-100">{impact.intervention}</p>
            <p className="mt-1 text-xs text-navy-300">Measured {formatDate(impact.measuredAt)} · both scores computed at the same night hour so they are comparable.</p>
          </>
        )}
        {summary && summary.interventions > 0 && (
          <p className="mt-3 text-xs text-teal-100">
            Across {summary.interventions} intervention{summary.interventions === 1 ? '' : 's'}: average {summary.avgBefore} → {summary.avgAfter} (+{summary.avgGain}).
          </p>
        )}
      </div>
    </div>
  );
}
