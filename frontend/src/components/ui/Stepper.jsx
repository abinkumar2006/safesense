import { Check } from 'lucide-react';
import { formatDateTime } from '../../utils/format.js';

/**
 * Horizontal (compact) or vertical status tracker.
 * steps: [{ key, label, at?, note?, actor? }], current: index of the latest completed step.
 */
export default function Stepper({ steps, current, vertical = false }) {
  if (vertical) {
    return (
      <ol className="relative space-y-4" aria-label="Status history">
        {steps.map((s, i) => {
          const done = i <= current;
          return (
            <li key={s.key} className="relative flex gap-3">
              {i < steps.length - 1 && (
                <span className={`absolute left-[11px] top-6 h-[calc(100%-4px)] w-0.5 ${i < current ? 'bg-teal-500' : 'bg-navy-100'}`} aria-hidden="true" />
              )}
              <span
                className={`relative z-10 flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-xs font-semibold ${
                  done ? 'bg-teal-600 text-white' : 'border-2 border-navy-200 bg-white text-navy-400'
                }`}
              >
                {done ? <Check className="h-3.5 w-3.5" aria-hidden="true" /> : i + 1}
              </span>
              <div className="min-w-0 pb-1">
                <p className={`text-sm font-medium ${done ? 'text-navy-900' : 'text-navy-400'}`}>{s.label}</p>
                {s.at && (
                  <p className="text-xs text-navy-500">
                    {formatDateTime(s.at)}
                    {s.actor ? ` · ${s.actor}` : ''}
                  </p>
                )}
                {s.note && <p className="mt-0.5 text-xs text-navy-600">{s.note}</p>}
              </div>
            </li>
          );
        })}
      </ol>
    );
  }
  return (
    <ol className="flex w-full items-start" aria-label="Status progress">
      {steps.map((s, i) => {
        const done = i <= current;
        return (
          <li key={s.key} className="relative flex flex-1 flex-col items-center text-center">
            {i > 0 && (
              <span className={`absolute right-1/2 top-3 h-0.5 w-full ${i <= current ? 'bg-teal-500' : 'bg-navy-100'}`} aria-hidden="true" />
            )}
            <span
              className={`relative z-10 flex h-6 w-6 items-center justify-center rounded-full text-[11px] font-semibold ${
                done ? 'bg-teal-600 text-white' : 'border-2 border-navy-200 bg-white text-navy-400'
              } ${i === current ? 'ring-4 ring-teal-100' : ''}`}
              aria-current={i === current ? 'step' : undefined}
            >
              {done ? <Check className="h-3.5 w-3.5" aria-hidden="true" /> : i + 1}
            </span>
            <span className={`mt-1.5 px-0.5 text-[10px] font-medium leading-tight sm:text-xs ${done ? 'text-navy-800' : 'text-navy-400'}`}>{s.label}</span>
          </li>
        );
      })}
    </ol>
  );
}
