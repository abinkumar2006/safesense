import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { CircleMarker, Polyline, Popup, Tooltip as LTooltip } from 'react-leaflet';
import { Activity, ArrowRight, Construction, FileText, Hammer, Lightbulb, Radar, Sparkles, UserCheck, Users, Wrench } from 'lucide-react';
import Card from '../../components/ui/Card.jsx';
import Button, { LinkButton } from '../../components/ui/Button.jsx';
import Badge from '../../components/ui/Badge.jsx';
import Field from '../../components/ui/Field.jsx';
import Modal from '../../components/ui/Modal.jsx';
import { ScorePill } from '../../components/ui/ScoreGauge.jsx';
import { EmptyState, ErrorBanner, SkeletonCard } from '../../components/ui/Feedback.jsx';
import BaseMap, { FitBounds, InvalidateOnResize } from '../../components/map/BaseMap.jsx';
import ImpactPanel from '../../components/ImpactPanel.jsx';
import { govApi } from '../../api/services.js';
import { errorMessage } from '../../api/client.js';
import { useToast } from '../../context/ToastContext.jsx';
import { DEMO_CENTER, DEPARTMENTS } from '../../utils/constants.js';
import { formatDate, formatDistance } from '../../utils/format.js';

const STATUS = {
  DETECTED: { tone: 'danger', label: 'Detected' },
  ASSIGNED: { tone: 'info', label: 'Assigned' },
  IN_PROGRESS: { tone: 'warning', label: 'In progress' },
  RESOLVED: { tone: 'success', label: 'Resolved' },
};

/** High-risk corridor detection, AI recommendations and the corridor workflow. */
export default function Corridors() {
  const toast = useToast();
  const [list, setList] = useState(null);
  const [error, setError] = useState('');
  const [detecting, setDetecting] = useState(false);
  const [dialog, setDialog] = useState(null); // { type: 'assign'|'start'|'resolve', corridor }
  const [dept, setDept] = useState(DEPARTMENTS[0]);
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState(null);
  const [focusId, setFocusId] = useState(null);

  const load = useCallback(async () => {
    setError('');
    try {
      setList(await govApi.corridors());
    } catch (e) {
      setError(errorMessage(e, 'Could not load corridors'));
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const detect = async () => {
    setDetecting(true);
    try {
      const r = await govApi.detect();
      setList(r.corridors);
      toast.success(r.created ? `Detection found ${r.created} new corridor${r.created === 1 ? '' : 's'} (${r.updated} updated).` : `No new corridors found · ${r.updated} existing updated.`);
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setDetecting(false);
    }
  };

  const openDialog = (type, corridor) => {
    setDialog({ type, corridor });
    setDept(corridor.assignedTo || DEPARTMENTS[0]);
    setNote('');
  };

  const confirm = async () => {
    const { type, corridor } = dialog;
    setBusy(true);
    try {
      let updated;
      if (type === 'assign') updated = await govApi.assign(corridor.id, { department: dept, note: note.trim() || null });
      else if (type === 'start') updated = await govApi.start(corridor.id, { note: note.trim() || null });
      else updated = await govApi.resolve(corridor.id, { note: note.trim() || null });
      setList((l) => l.map((c) => (c.id === updated.id ? updated : c)));
      setDialog(null);
      if (type === 'resolve') {
        setResult(updated);
        toast.success(`Corridor resolved. Night-time score ${updated.beforeScore} → ${updated.afterScore}.`);
      } else toast.success(type === 'assign' ? `Assigned to ${dept}. Linked reports were updated.` : 'Work marked as in progress.');
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  const points = useMemo(() => (list || []).flatMap((c) => [[c.startLat, c.startLng], [c.endLat, c.endLng]]), [list]);
  const open = (list || []).filter((c) => c.status !== 'RESOLVED');

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="page-title">High-risk corridors</h1>
          <p className="muted">Faulty lights, reports and incidents clustered into stretches that need action — with an AI recommendation for each.</p>
        </div>
        <Button icon={Radar} loading={detecting} onClick={detect}>Run detection</Button>
      </div>

      <ErrorBanner message={error} onRetry={load} />

      <div className="grid gap-5 xl:grid-cols-[1fr_1.15fr]">
        <div className="xl:sticky xl:top-20 xl:self-start">
          <BaseMap center={DEMO_CENTER} zoom={14} className="h-[340px] w-full xl:h-[560px]" ariaLabel="Corridor map">
            <InvalidateOnResize />
            {(list || []).map((c) => (
              <Polyline key={c.id} positions={[[c.startLat, c.startLng], [c.endLat, c.endLng]]}
                pathOptions={{ color: c.status === 'RESOLVED' ? '#16a34a' : '#dc2626', weight: focusId === c.id ? 14 : 10, opacity: 0.75, lineCap: 'round' }}
                eventHandlers={{ click: () => { setFocusId(c.id); document.getElementById(`corridor-${c.id}`)?.scrollIntoView({ behavior: 'smooth', block: 'center' }); } }}>
                <LTooltip sticky>{c.name} · {c.currentScore}</LTooltip>
              </Polyline>
            ))}
            {(list || []).map((c) => (
              <CircleMarker key={`m${c.id}`} center={[c.centerLat, c.centerLng]} radius={7} pathOptions={{ color: '#fff', weight: 2, fillColor: '#13203d', fillOpacity: 1 }}>
                <Popup><p className="font-semibold">{c.name}</p><p className="text-xs">{c.summary}</p></Popup>
              </CircleMarker>
            ))}
            {points.length > 0 && <FitBounds points={points} padding={60} />}
          </BaseMap>
          <p className="mt-2 text-xs text-navy-500">Red = open high-risk corridor · Green = resolved. Scores are engine scores at 22:00.</p>
        </div>

        <div className="space-y-4">
          {!list && !error && [0, 1, 2].map((i) => <SkeletonCard key={i} lines={4} />)}
          {list && list.length === 0 && <EmptyState icon={Radar} title="No corridors yet" message="Run detection to cluster faulty lights, reports and incidents." />}
          {list && open.length === 0 && list.length > 0 && <p className="rounded-xl bg-safe-50 p-3 text-sm text-safe-700">All detected corridors are resolved.</p>}
          {list?.map((c) => {
            const st = STATUS[c.status];
            return (
              <Card key={c.id} id={`corridor-${c.id}`} className={focusId === c.id ? 'ring-2 ring-teal-400' : ''}>
                <div className="flex items-start justify-between gap-3">
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <h2 className="font-semibold text-navy-900">{c.name}</h2>
                      <Badge tone={st.tone}>{st.label}</Badge>
                    </div>
                    <p className="mt-0.5 text-xs text-navy-500">
                      {formatDistance(c.lengthM)} long · detected {formatDate(c.detectedAt)}
                      {c.assignedTo ? ` · ${c.assignedTo}` : ''}
                    </p>
                  </div>
                  <div className="text-center">
                    <ScorePill score={c.currentScore} />
                    <p className="mt-1 text-[10px] text-navy-400">night</p>
                  </div>
                </div>

                <p className="mt-3 text-sm font-medium text-navy-800">{c.summary}</p>
                {c.headline && c.status !== 'RESOLVED' && <p className="mt-1 text-xs text-navy-500">{c.headline}</p>}

                <div className="mt-3 flex flex-wrap gap-2 text-xs">
                  <span className="chip border-navy-100 text-navy-700"><Lightbulb className="h-3.5 w-3.5" aria-hidden="true" /> {c.faultyLights}/{c.totalLights} lights faulty</span>
                  <span className="chip border-navy-100 text-navy-700"><FileText className="h-3.5 w-3.5" aria-hidden="true" /> {c.reportCount} open reports</span>
                  <span className="chip border-navy-100 text-navy-700"><Activity className="h-3.5 w-3.5" aria-hidden="true" /> {c.incidentCount} incidents (12 mo)</span>
                  <span className="chip border-navy-100 text-navy-700"><Construction className="h-3.5 w-3.5" aria-hidden="true" /> {c.openInfraIssues} road defects</span>
                  <span className="chip border-navy-100 text-navy-700"><Users className="h-3.5 w-3.5" aria-hidden="true" /> activity {c.nightActivity}/100 at night</span>
                </div>

                {c.status !== 'RESOLVED' && c.recommendation && (
                  <div className="mt-4 flex gap-3 rounded-2xl bg-navy-900 p-4 text-white">
                    <Sparkles className="mt-0.5 h-5 w-5 shrink-0 text-teal-300" aria-hidden="true" />
                    <div>
                      <p className="text-xs font-semibold uppercase tracking-wider text-teal-300">AI recommendation</p>
                      <p className="mt-1 text-sm">{c.recommendation}</p>
                    </div>
                  </div>
                )}

                {c.status === 'RESOLVED' && c.beforeScore != null && (
                  <div className="mt-4 flex items-center justify-between gap-3 rounded-2xl bg-safe-50 p-4">
                    <div className="flex items-center gap-3 text-safe-700">
                      <span className="text-2xl font-bold tabular-nums text-danger-600">{c.beforeScore}</span>
                      <ArrowRight className="h-5 w-5" aria-hidden="true" />
                      <span className="text-2xl font-bold tabular-nums">{c.afterScore}</span>
                      <span className="text-sm font-semibold">+{c.afterScore - c.beforeScore} safety points</span>
                    </div>
                    <Link to="/gov/impact" className="text-sm font-semibold text-teal-700 hover:underline">Impact</Link>
                  </div>
                )}

                {c.status !== 'RESOLVED' && (
                  <div className="mt-4 flex flex-wrap gap-2">
                    {(c.status === 'DETECTED' || c.status === 'ASSIGNED') && (
                      <Button variant={c.status === 'DETECTED' ? 'primary' : 'secondary'} size="sm" icon={UserCheck} onClick={() => openDialog('assign', c)}>
                        {c.status === 'DETECTED' ? 'Assign' : 'Reassign'}
                      </Button>
                    )}
                    {c.status === 'ASSIGNED' && <Button size="sm" icon={Hammer} onClick={() => openDialog('start', c)}>Start work</Button>}
                    {c.status !== 'DETECTED' && <Button size="sm" variant={c.status === 'IN_PROGRESS' ? 'primary' : 'secondary'} icon={Wrench} onClick={() => openDialog('resolve', c)}>Resolve &amp; measure</Button>}
                  </div>
                )}
              </Card>
            );
          })}
        </div>
      </div>

      <Modal open={Boolean(dialog)} onClose={() => setDialog(null)}
        title={dialog?.type === 'assign' ? 'Assign corridor' : dialog?.type === 'start' ? 'Start work' : 'Resolve corridor'}
        description={dialog?.corridor.name}
        footer={<><Button variant="secondary" onClick={() => setDialog(null)}>Cancel</Button><Button loading={busy} onClick={confirm}>Confirm</Button></>}>
        <div className="space-y-4">
          {dialog?.type === 'assign' && (
            <Field as="select" label="Department / team" value={dept} onChange={(e) => setDept(e.target.value)}>
              {DEPARTMENTS.map((d) => <option key={d} value={d}>{d}</option>)}
            </Field>
          )}
          {dialog?.type === 'resolve' && (
            <p className="rounded-xl bg-teal-50 p-3 text-sm text-navy-700">
              This marks the corridor's faulty streetlights and road defects repaired, resolves its linked reports (reporters are notified),
              and records the night-time safety score before and after.
            </p>
          )}
          <Field as="textarea" label="Note" value={note} onChange={(e) => setNote(e.target.value)} maxLength={600}
            placeholder={dialog?.type === 'resolve' ? 'e.g. LED retrofit of 10 poles; night patrol added' : 'Optional'} />
        </div>
      </Modal>

      <Modal open={Boolean(result)} onClose={() => setResult(null)} title="Intervention measured" size="lg"
        footer={<><Button variant="secondary" onClick={() => setResult(null)}>Close</Button><LinkButton to="/gov/impact">Open Impact Tracker</LinkButton></>}>
        {result && (
          <ImpactPanel compact impact={{ title: result.name, beforeScore: result.beforeScore, afterScore: result.afterScore, scoreHour: 22, intervention: result.note, measuredAt: result.resolvedAt }} />
        )}
      </Modal>
    </div>
  );
}
