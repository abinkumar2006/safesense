import { useState } from 'react';
import { ChevronDown, Copy, MapPin, ThumbsUp } from 'lucide-react';
import Badge from './ui/Badge.jsx';
import Card from './ui/Card.jsx';
import Stepper from './ui/Stepper.jsx';
import { assetUrl } from '../api/client.js';
import { CATEGORY_BY_VALUE, STATUSES, STATUS_TONE } from '../utils/constants.js';
import { formatDistance, timeAgo } from '../utils/format.js';

/** Builds stepper steps from a report's status history. */
export function stepsFor(report) {
  const byStatus = {};
  (report.history || []).forEach((h) => {
    byStatus[h.status] = h;
  });
  return STATUSES.map((s) => ({
    key: s.value,
    label: s.label,
    at: byStatus[s.value]?.changedAt,
    note: byStatus[s.value]?.note,
    actor: byStatus[s.value]?.actorName,
  }));
}

export function statusIndex(status) {
  return Math.max(0, STATUSES.findIndex((s) => s.value === status));
}

/** Report card with a compact status stepper and an expandable timeline. */
export default function ReportCard({ report, onUpvote, upvoting = false, showReporter = false, highlight = false }) {
  const [open, setOpen] = useState(highlight);
  const cat = CATEGORY_BY_VALUE[report.category];
  const Icon = cat?.icon || MapPin;
  const steps = stepsFor(report);
  const current = statusIndex(report.status);

  return (
    <Card className={highlight ? 'ring-2 ring-teal-400' : ''}>
      <div className="flex items-start gap-3">
        <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-navy-50 text-navy-700">
          <Icon className="h-5 w-5" aria-hidden="true" />
        </span>
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2">
            <h3 className="font-semibold text-navy-900">{report.categoryLabel}</h3>
            <Badge tone={STATUS_TONE[report.status]}>{report.statusLabel}</Badge>
            {report.duplicateCount > 0 && (
              <Badge tone="neutral" icon={Copy}>
                {report.duplicateCount} similar nearby
              </Badge>
            )}
          </div>
          <p className="mt-0.5 text-xs text-navy-500">
            #{report.id}
            {report.areaName ? ` · ${report.areaName}` : ''} · {timeAgo(report.createdAt)}
            {report.distanceM != null ? ` · ${formatDistance(report.distanceM)} away` : ''}
            {showReporter && report.reporterName ? ` · by ${report.reporterName}` : ''}
          </p>
        </div>
        {report.photos?.[0] && (
          <img src={assetUrl(report.photos[0])} alt="Report photo" className="h-14 w-14 shrink-0 rounded-xl object-cover" loading="lazy" />
        )}
      </div>

      <p className="mt-3 text-sm text-navy-700">{report.description}</p>

      <div className="mt-4">
        <Stepper steps={steps} current={current} />
      </div>

      <div className="mt-4 flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          {onUpvote && !report.mine && report.status !== 'RESOLVED' ? (
            <button
              type="button"
              onClick={() => onUpvote(report)}
              disabled={upvoting}
              className={`chip ${report.upvotedByMe ? 'border-teal-500 bg-teal-50 text-teal-800' : 'border-navy-200 text-navy-700 hover:bg-navy-50'}`}
              aria-pressed={report.upvotedByMe}
            >
              <ThumbsUp className="h-3.5 w-3.5" aria-hidden="true" /> Me too · {report.upvoteCount}
            </button>
          ) : (
            <span className="chip border-navy-100 text-navy-500">
              <ThumbsUp className="h-3.5 w-3.5" aria-hidden="true" /> {report.upvoteCount} upvote{report.upvoteCount === 1 ? '' : 's'}
            </span>
          )}
          {report.assignedTo && <span className="text-xs text-navy-500">Assigned: {report.assignedTo}</span>}
        </div>
        <button
          type="button"
          onClick={() => setOpen((o) => !o)}
          className="inline-flex items-center gap-1 text-sm font-medium text-teal-700 hover:text-teal-800"
          aria-expanded={open}
        >
          Timeline <ChevronDown className={`h-4 w-4 transition ${open ? 'rotate-180' : ''}`} aria-hidden="true" />
        </button>
      </div>

      {open && (
        <div className="mt-4 border-t border-navy-100 pt-4">
          <Stepper steps={steps} current={current} vertical />
          {report.resolutionNote && <p className="mt-3 rounded-xl bg-safe-50 p-3 text-sm text-safe-700">Resolution: {report.resolutionNote}</p>}
        </div>
      )}
    </Card>
  );
}
