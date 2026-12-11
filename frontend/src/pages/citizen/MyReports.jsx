import { useCallback, useEffect, useMemo, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { FileText, MapPin, PlusCircle } from 'lucide-react';
import ReportCard from '../../components/ReportCard.jsx';
import { LinkButton } from '../../components/ui/Button.jsx';
import { EmptyState, ErrorBanner, SkeletonCard } from '../../components/ui/Feedback.jsx';
import { reportApi } from '../../api/services.js';
import { errorMessage } from '../../api/client.js';
import { useToast } from '../../context/ToastContext.jsx';
import { useGeolocation } from '../../hooks/useGeolocation.js';

const FILTERS = [
  { v: 'ALL', l: 'All' },
  { v: 'OPEN', l: 'Open' },
  { v: 'RESOLVED', l: 'Resolved' },
];

/** "My Reports" with a status tracker per report, plus a nearby community tab with "me too" upvotes. */
export default function MyReports() {
  const toast = useToast();
  const [params] = useSearchParams();
  const focus = Number(params.get('focus')) || null;
  const [tab, setTab] = useState('mine');
  const [filter, setFilter] = useState('ALL');
  const [mine, setMine] = useState(null);
  const [nearby, setNearby] = useState(null);
  const [error, setError] = useState('');
  const [busyId, setBusyId] = useState(null);
  const { position } = useGeolocation({ auto: tab === 'nearby' });

  const loadMine = useCallback(async () => {
    setError('');
    try {
      const r = await reportApi.mine(0, 100);
      setMine(r.content);
    } catch (e) {
      setError(errorMessage(e, 'Could not load your reports'));
    }
  }, []);

  useEffect(() => {
    loadMine();
  }, [loadMine]);

  useEffect(() => {
    if (tab !== 'nearby' || !position) return;
    setNearby(null);
    reportApi
      .list({ lat: position.lat, lng: position.lng, radiusM: 3000, status: 'OPEN', size: 30 })
      .then((r) => setNearby(r.content))
      .catch((e) => setError(errorMessage(e)));
  }, [tab, position]);

  useEffect(() => {
    if (focus && mine) {
      setTimeout(() => document.getElementById(`report-${focus}`)?.scrollIntoView({ behavior: 'smooth', block: 'center' }), 150);
    }
  }, [focus, mine]);

  const upvote = async (r) => {
    setBusyId(r.id);
    try {
      const res = await reportApi.upvote(r.id);
      setNearby((list) => list.map((x) => (x.id === r.id ? { ...x, upvotedByMe: res.upvoted, upvoteCount: res.upvoteCount } : x)));
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusyId(null);
    }
  };

  const visible = useMemo(() => {
    if (!mine) return null;
    if (filter === 'OPEN') return mine.filter((r) => r.status !== 'RESOLVED');
    if (filter === 'RESOLVED') return mine.filter((r) => r.status === 'RESOLVED');
    return mine;
  }, [mine, filter]);

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="page-title">Reports</h1>
          <p className="muted">Track every report from submission to resolution.</p>
        </div>
        <LinkButton to="/app/report" icon={PlusCircle}>New report</LinkButton>
      </div>

      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="inline-flex rounded-xl bg-navy-100/70 p-1" role="tablist">
          {[
            { v: 'mine', l: 'My reports' },
            { v: 'nearby', l: 'Nearby community' },
          ].map((t) => (
            <button key={t.v} type="button" role="tab" aria-selected={tab === t.v} onClick={() => setTab(t.v)}
              className={`rounded-lg px-4 py-1.5 text-sm font-medium ${tab === t.v ? 'bg-white text-navy-900 shadow-card' : 'text-navy-600'}`}>
              {t.l}
            </button>
          ))}
        </div>
        {tab === 'mine' && (
          <div className="flex gap-1.5">
            {FILTERS.map((f) => (
              <button key={f.v} type="button" onClick={() => setFilter(f.v)} aria-pressed={filter === f.v}
                className={`chip ${filter === f.v ? 'border-teal-500 bg-teal-50 text-teal-800' : 'border-navy-200 bg-white text-navy-600'}`}>
                {f.l}
              </button>
            ))}
          </div>
        )}
      </div>

      <ErrorBanner message={error} onRetry={loadMine} />

      {tab === 'mine' && (
        <div className="space-y-4">
          {!visible && [0, 1].map((i) => <SkeletonCard key={i} lines={4} />)}
          {visible && visible.length === 0 && (
            <EmptyState icon={FileText} title={filter === 'ALL' ? 'No reports yet' : 'Nothing here'}
              message="Spotted a faulty streetlight or an unsafe place? Report it and follow it until it's fixed."
              action={<LinkButton to="/app/report" icon={PlusCircle}>Report an issue</LinkButton>} />
          )}
          {visible?.map((r) => (
            <div id={`report-${r.id}`} key={r.id}>
              <ReportCard report={r} highlight={r.id === focus} />
            </div>
          ))}
        </div>
      )}

      {tab === 'nearby' && (
        <div className="space-y-4">
          {!nearby && [0, 1].map((i) => <SkeletonCard key={i} lines={4} />)}
          {nearby && nearby.length === 0 && <EmptyState icon={MapPin} title="No open reports within 3 km" message="Your area looks clear right now." />}
          {nearby?.map((r) => (
            <ReportCard key={r.id} report={r} onUpvote={upvote} upvoting={busyId === r.id} showReporter />
          ))}
        </div>
      )}
    </div>
  );
}
