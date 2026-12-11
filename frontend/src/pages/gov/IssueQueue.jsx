import { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { Marker } from 'react-leaflet';
import { ChevronLeft, ChevronRight, ClipboardCheck, Copy, Filter, Hammer, ListChecks, ThumbsUp, UserCheck, Wrench } from 'lucide-react';
import Card from '../../components/ui/Card.jsx';
import Button from '../../components/ui/Button.jsx';
import Badge from '../../components/ui/Badge.jsx';
import Field from '../../components/ui/Field.jsx';
import Modal from '../../components/ui/Modal.jsx';
import Stepper from '../../components/ui/Stepper.jsx';
import { ScorePill } from '../../components/ui/ScoreGauge.jsx';
import { EmptyState, ErrorBanner, Skeleton } from '../../components/ui/Feedback.jsx';
import BaseMap, { pinIcon } from '../../components/map/BaseMap.jsx';
import { stepsFor, statusIndex } from '../../components/ReportCard.jsx';
import { govApi, reportApi } from '../../api/services.js';
import { assetUrl, errorMessage } from '../../api/client.js';
import { useToast } from '../../context/ToastContext.jsx';
import { CATEGORIES, CATEGORY_BY_VALUE, DEPARTMENTS, STATUSES, STATUS_TONE } from '../../utils/constants.js';
import { formatDateTime, timeAgo } from '../../utils/format.js';

const NEXT_ACTIONS = {
  REPORTED: [{ status: 'VERIFIED', label: 'Verify', icon: ClipboardCheck }],
  VERIFIED: [{ status: 'ASSIGNED', label: 'Assign', icon: UserCheck }],
  ASSIGNED: [{ status: 'IN_PROGRESS', label: 'Mark in progress', icon: Hammer }],
  IN_PROGRESS: [{ status: 'RESOLVED', label: 'Resolve', icon: Wrench }],
};

/** Prioritised issue queue with filters and the verify → assign → in progress → resolve workflow. */
export default function IssueQueue() {
  const toast = useToast();
  const [params, setParams] = useSearchParams();
  const [filters, setFilters] = useState({ category: '', status: 'OPEN', area: '', from: '', to: '' });
  const [options, setOptions] = useState({ areas: [] });
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const [selected, setSelected] = useState(null);

  useEffect(() => {
    govApi.filters().then(setOptions).catch(() => {});
  }, []);

  const load = useCallback(async () => {
    setError('');
    try {
      const clean = Object.fromEntries(Object.entries(filters).filter(([, v]) => v));
      setData(await govApi.issues({ ...clean, page, size: 15 }));
    } catch (e) {
      setError(errorMessage(e, 'Could not load the issue queue'));
    }
  }, [filters, page]);

  useEffect(() => {
    load();
  }, [load]);

  // deep link: /gov/issues?focus=ID opens that report
  useEffect(() => {
    const focus = Number(params.get('focus'));
    if (!focus) return;
    reportApi.get(focus).then(setSelected).catch(() => toast.error('That report could not be found.'));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const setFilter = (k) => (e) => {
    setPage(0);
    setFilters((f) => ({ ...f, [k]: e.target.value }));
  };

  const onUpdated = (r) => {
    setSelected(r);
    setData((d) => d && { ...d, content: d.content.map((x) => (x.id === r.id ? r : x)) });
    load();
  };

  return (
    <div className="space-y-5">
      <div>
        <h1 className="page-title">Issue queue</h1>
        <p className="muted">Ranked by severity, duplicates, upvotes, incident history and night-time risk from the engine.</p>
      </div>

      <Card>
        <div className="mb-3 flex items-center gap-2 text-sm font-semibold text-navy-800"><Filter className="h-4 w-4" aria-hidden="true" /> Filters</div>
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-5">
          <Field as="select" label="Category" value={filters.category} onChange={setFilter('category')}>
            <option value="">All categories</option>
            {CATEGORIES.map((c) => <option key={c.value} value={c.value}>{c.label}</option>)}
          </Field>
          <Field as="select" label="Status" value={filters.status} onChange={setFilter('status')}>
            <option value="OPEN">Open (not resolved)</option>
            <option value="ALL">All statuses</option>
            {STATUSES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
          </Field>
          <Field as="select" label="Area" value={filters.area} onChange={setFilter('area')}>
            <option value="">All areas</option>
            {options.areas.map((a) => <option key={a} value={a}>{a}</option>)}
          </Field>
          <Field label="From" type="date" value={filters.from} onChange={setFilter('from')} />
          <Field label="To" type="date" value={filters.to} onChange={setFilter('to')} />
        </div>
      </Card>

      <ErrorBanner message={error} onRetry={load} />

      {!data && !error && <div className="space-y-2">{Array.from({ length: 6 }).map((_, i) => <Skeleton key={i} className="h-16" />)}</div>}
      {data && data.content.length === 0 && <EmptyState icon={ListChecks} title="No issues match these filters" message="Try a wider date range or another status." />}

      {data && data.content.length > 0 && (
        <Card padded={false} className="overflow-hidden">
          {/* desktop table */}
          <table className="hidden w-full text-left text-sm md:table">
            <thead className="bg-navy-50 text-xs uppercase tracking-wider text-navy-500">
              <tr>
                <th scope="col" className="px-4 py-3">Priority</th>
                <th scope="col" className="px-4 py-3">Issue</th>
                <th scope="col" className="px-4 py-3">Area</th>
                <th scope="col" className="px-4 py-3">Night score</th>
                <th scope="col" className="px-4 py-3">Signals</th>
                <th scope="col" className="px-4 py-3">Status</th>
                <th scope="col" className="px-4 py-3">Reported</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-navy-100">
              {data.content.map((r) => (
                <tr key={r.id} onClick={() => setSelected(r)} onKeyDown={(e) => e.key === 'Enter' && setSelected(r)} tabIndex={0}
                  className="cursor-pointer hover:bg-navy-50/60 focus:bg-navy-50" aria-label={`Open report ${r.id}`}>
                  <td className="px-4 py-3 text-base font-bold tabular-nums text-navy-900">{Math.round(r.priorityScore)}</td>
                  <td className="max-w-xs px-4 py-3">
                    <p className="font-semibold text-navy-900">{r.categoryLabel} <span className="font-normal text-navy-400">#{r.id}</span></p>
                    <p className="truncate text-xs text-navy-500">{r.description}</p>
                  </td>
                  <td className="px-4 py-3 text-navy-700">{r.areaName || '—'}</td>
                  <td className="px-4 py-3"><ScorePill score={r.nightScore} /></td>
                  <td className="px-4 py-3 text-xs text-navy-600">
                    <span className="inline-flex items-center gap-1"><ThumbsUp className="h-3 w-3" aria-hidden="true" /> {r.upvoteCount}</span>
                    {r.duplicateCount > 0 && <span className="ml-2 inline-flex items-center gap-1"><Copy className="h-3 w-3" aria-hidden="true" /> {r.duplicateCount}</span>}
                    <span className="ml-2">Sev {r.severity}</span>
                  </td>
                  <td className="px-4 py-3"><Badge tone={STATUS_TONE[r.status]}>{r.statusLabel}</Badge></td>
                  <td className="px-4 py-3 text-xs text-navy-500">{timeAgo(r.createdAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          {/* mobile cards */}
          <ul className="divide-y divide-navy-100 md:hidden">
            {data.content.map((r) => (
              <li key={r.id}>
                <button type="button" onClick={() => setSelected(r)} className="flex w-full items-center gap-3 px-4 py-3 text-left">
                  <span className="w-9 text-center text-base font-bold tabular-nums text-navy-900">{Math.round(r.priorityScore)}</span>
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-semibold text-navy-900">{r.categoryLabel} · {r.areaName}</p>
                    <p className="truncate text-xs text-navy-500">{r.description}</p>
                    <div className="mt-1"><Badge tone={STATUS_TONE[r.status]}>{r.statusLabel}</Badge></div>
                  </div>
                  <ScorePill score={r.nightScore} />
                </button>
              </li>
            ))}
          </ul>
          <div className="flex items-center justify-between border-t border-navy-100 px-4 py-3 text-sm text-navy-600">
            <span>{data.totalElements} issue{data.totalElements === 1 ? '' : 's'} · page {data.page + 1} of {Math.max(1, data.totalPages)}</span>
            <span className="flex gap-2">
              <Button variant="secondary" size="sm" icon={ChevronLeft} disabled={page === 0} onClick={() => setPage((p) => p - 1)}>Prev</Button>
              <Button variant="secondary" size="sm" disabled={page + 1 >= data.totalPages} onClick={() => setPage((p) => p + 1)}>
                Next <ChevronRight className="h-4 w-4" aria-hidden="true" />
              </Button>
            </span>
          </div>
        </Card>
      )}

      <IssueDetailModal report={selected} onClose={() => { setSelected(null); if (params.get('focus')) setParams({}); }} onUpdated={onUpdated} />
    </div>
  );
}

function IssueDetailModal({ report, onClose, onUpdated }) {
  const toast = useToast();
  const [action, setAction] = useState(null);
  const [note, setNote] = useState('');
  const [dept, setDept] = useState(DEPARTMENTS[0]);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    setAction(null);
    setNote('');
    setDept(report?.assignedTo || DEPARTMENTS[0]);
  }, [report?.id, report?.assignedTo]);

  if (!report) return null;
  const actions = NEXT_ACTIONS[report.status] || [];
  const Icon = CATEGORY_BY_VALUE[report.category]?.icon;

  const submit = async (status) => {
    setBusy(true);
    try {
      const updated = await reportApi.updateStatus(report.id, {
        status,
        note: note.trim() || null,
        assignedTo: status === 'ASSIGNED' || !report.assignedTo ? dept : null,
      });
      toast.success(`Report #${report.id} is now ${updated.statusLabel}. The reporter was notified.`);
      setAction(null);
      setNote('');
      onUpdated(updated);
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal open onClose={onClose} title={`${report.categoryLabel} · #${report.id}`} description={`${report.areaName || 'Unknown area'} · reported ${formatDateTime(report.createdAt)} by ${report.reporterName}`} size="lg">
      <div className="grid gap-5 md:grid-cols-[1.2fr_1fr]">
        <div className="space-y-4">
          <div className="flex flex-wrap gap-2">
            <Badge tone={STATUS_TONE[report.status]}>{report.statusLabel}</Badge>
            <Badge tone="navy">Priority {Math.round(report.priorityScore)}</Badge>
            <Badge tone="neutral">Severity {report.severity}/5</Badge>
            <Badge tone="neutral" icon={ThumbsUp}>{report.upvoteCount}</Badge>
            {report.duplicateCount > 0 && <Badge tone="warning" icon={Copy}>{report.duplicateCount} duplicates nearby</Badge>}
            {report.corridorId && <Badge tone="danger">In corridor #{report.corridorId}</Badge>}
          </div>
          <div className="flex gap-3">
            {Icon && <Icon className="mt-0.5 h-5 w-5 shrink-0 text-navy-400" aria-hidden="true" />}
            <p className="text-sm text-navy-700">{report.description}</p>
          </div>
          {report.photos?.length > 0 && (
            <div className="flex gap-2">
              {report.photos.map((p) => (
                <a key={p} href={assetUrl(p)} target="_blank" rel="noreferrer">
                  <img src={assetUrl(p)} alt="Report photo" className="h-24 w-24 rounded-xl object-cover" />
                </a>
              ))}
            </div>
          )}
          <div className="rounded-2xl bg-navy-50 p-3 text-sm">
            <p className="flex items-center gap-2 font-medium text-navy-800">Engine night-time score here: <ScorePill score={report.nightScore} className="h-7" /></p>
            {report.assignedTo && <p className="mt-1 text-navy-600">Assigned to <span className="font-semibold">{report.assignedTo}</span></p>}
          </div>

          {actions.length > 0 && !action && (
            <div className="flex flex-wrap gap-2">
              {actions.map((a) => (
                <Button key={a.status} icon={a.icon} onClick={() => setAction(a.status)}>{a.label}</Button>
              ))}
              {report.status !== 'IN_PROGRESS' && (
                <Button variant="secondary" icon={Wrench} onClick={() => setAction('RESOLVED')}>Resolve directly</Button>
              )}
            </div>
          )}

          {action && (
            <div className="space-y-3 rounded-2xl border border-teal-200 bg-teal-50/50 p-4">
              <p className="text-sm font-semibold text-navy-900">
                {action === 'VERIFIED' && 'Verify this report'}
                {action === 'ASSIGNED' && 'Assign to a team'}
                {action === 'IN_PROGRESS' && 'Mark work as started'}
                {action === 'RESOLVED' && 'Resolve this report'}
              </p>
              {(action === 'ASSIGNED' || (!report.assignedTo && statusIndex(action) >= 2)) && (
                <Field as="select" label="Department / team" value={dept} onChange={(e) => setDept(e.target.value)}>
                  {DEPARTMENTS.map((d) => <option key={d} value={d}>{d}</option>)}
                </Field>
              )}
              <Field as="textarea" label="Note (visible to the reporter)" value={note} onChange={(e) => setNote(e.target.value)} maxLength={1000}
                placeholder={action === 'RESOLVED' ? 'e.g. Replaced 2 lamps and checked after dark' : 'Optional'} />
              {action === 'RESOLVED' && (report.category === 'FAULTY_STREETLIGHT' || report.category === 'DAMAGED_ROAD') && (
                <p className="text-xs text-navy-600">Resolving marks the matching asset repaired and records a before/after safety score.</p>
              )}
              <div className="flex gap-2">
                <Button variant="secondary" onClick={() => setAction(null)}>Cancel</Button>
                <Button loading={busy} onClick={() => submit(action)}>Confirm</Button>
              </div>
            </div>
          )}
        </div>
        <div className="space-y-4">
          <BaseMap center={{ lat: report.lat, lng: report.lng }} zoom={16} className="h-48 w-full" scrollWheelZoom={false} ariaLabel="Report location">
            <Marker position={[report.lat, report.lng]} icon={pinIcon('#dc2626', '!')} />
          </BaseMap>
          <div>
            <p className="label">Status history</p>
            <Stepper steps={stepsFor(report)} current={statusIndex(report.status)} vertical />
          </div>
        </div>
      </div>
    </Modal>
  );
}
