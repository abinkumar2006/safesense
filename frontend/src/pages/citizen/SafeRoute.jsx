import { useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { CircleMarker, Marker, Polyline, Popup, Tooltip as LTooltip } from 'react-leaflet';
import { AlertTriangle, ArrowDownUp, Car, Clock, Footprints, Moon, Navigation, Route as RouteIcon, ShieldCheck, Sparkles } from 'lucide-react';
import Card from '../../components/ui/Card.jsx';
import Button from '../../components/ui/Button.jsx';
import Badge, { BandBadge } from '../../components/ui/Badge.jsx';
import { EmptyState, ErrorBanner, Skeleton } from '../../components/ui/Feedback.jsx';
import { ScorePill } from '../../components/ui/ScoreGauge.jsx';
import PlaceSearch from '../../components/PlaceSearch.jsx';
import BaseMap, { FitBounds, InvalidateOnResize, pinIcon } from '../../components/map/BaseMap.jsx';
import { ShareLinkBox } from '../../components/ShareLive.jsx';
import { useSafety } from '../../context/SafetyContext.jsx';
import { useToast } from '../../context/ToastContext.jsx';
import { routeApi } from '../../api/services.js';
import { errorMessage } from '../../api/client.js';
import { bandByKey } from '../../utils/score.js';
import { formatDistance, formatDuration, hourLabel, toLocalInputValue } from '../../utils/format.js';
import { DEMO_CENTER } from '../../utils/constants.js';

export default function SafeRoute() {
  const navigate = useNavigate();
  const toast = useToast();
  const { startShare, share } = useSafety();
  const [origin, setOrigin] = useState(null);
  const [destination, setDestination] = useState(null);
  const [departure, setDeparture] = useState(toLocalInputValue(new Date()));
  const [mode, setMode] = useState('walking');
  const [weight, setWeight] = useState(0.6);
  const [result, setResult] = useState(null);
  const [selectedId, setSelectedId] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [errors, setErrors] = useState({});
  const [starting, setStarting] = useState(false);

  const submit = async (e) => {
    e?.preventDefault();
    const errs = {};
    if (!origin) errs.origin = 'Choose a starting point';
    if (!destination) errs.destination = 'Choose a destination';
    setErrors(errs);
    if (Object.keys(errs).length) return;
    setLoading(true);
    setError('');
    try {
      const res = await routeApi.safe({
        origin: { lat: origin.lat, lng: origin.lng, label: origin.label },
        destination: { lat: destination.lat, lng: destination.lng, label: destination.label },
        departureTime: departure ? new Date(departure).toISOString() : null,
        safetyWeight: weight,
        mode,
      });
      setResult(res);
      setSelectedId(res.recommendedId);
    } catch (err) {
      setError(errorMessage(err, 'Could not plan routes'));
      setResult(null);
    } finally {
      setLoading(false);
    }
  };

  const swap = () => {
    setOrigin(destination);
    setDestination(origin);
  };

  const selected = result?.routes.find((r) => r.id === selectedId);
  const fitPoints = useMemo(() => (result ? result.routes.flatMap((r) => [r.polyline[0], r.polyline[r.polyline.length - 1], r.polyline[Math.floor(r.polyline.length / 2)]]) : []), [result]);

  const startJourney = async () => {
    setStarting(true);
    try {
      const minutes = Math.min(480, Math.max(30, Math.round((selected?.durationS || 1800) / 60) + 30));
      await startShare(minutes);
      toast.success('Safe journey started — your live location link is ready to share.');
    } catch (err) {
      toast.error(errorMessage(err));
    } finally {
      setStarting(false);
    }
  };

  return (
    <div className="space-y-5">
      <div>
        <h1 className="page-title">AI Safe Route</h1>
        <p className="muted">Compare route alternatives by contextual safety, not just time.</p>
      </div>

      <Card as="form" onSubmit={submit} noValidate>
        <div className="grid gap-4 md:grid-cols-[1fr_auto_1fr] md:items-end">
          <PlaceSearch label="From" value={origin} onChange={setOrigin} placeholder="Start: address or place" error={errors.origin} near={origin || DEMO_CENTER} />
          <button type="button" onClick={swap} className="mx-auto mb-1 hidden h-10 w-10 items-center justify-center rounded-full border border-navy-200 text-navy-600 hover:bg-navy-50 md:flex" aria-label="Swap start and destination">
            <ArrowDownUp className="h-4 w-4 rotate-90" />
          </button>
          <PlaceSearch label="To" value={destination} onChange={setDestination} placeholder="Destination" error={errors.destination} near={origin || DEMO_CENTER} />
        </div>
        <div className="mt-4 grid gap-4 sm:grid-cols-3">
          <div>
            <label htmlFor="departure" className="label">Departure</label>
            <input id="departure" type="datetime-local" value={departure} onChange={(e) => setDeparture(e.target.value)} className="input" />
          </div>
          <div>
            <p className="label">Travel mode</p>
            <div className="grid grid-cols-2 gap-2" role="radiogroup" aria-label="Travel mode">
              {[
                { v: 'walking', l: 'Walk', i: Footprints },
                { v: 'driving', l: 'Ride', i: Car },
              ].map((m) => (
                <button key={m.v} type="button" role="radio" aria-checked={mode === m.v} onClick={() => setMode(m.v)}
                  className={`flex h-[42px] items-center justify-center gap-2 rounded-xl border text-sm font-medium ${mode === m.v ? 'border-teal-500 bg-teal-50 text-teal-800' : 'border-navy-200 text-navy-700 hover:bg-navy-50'}`}>
                  <m.i className="h-4 w-4" aria-hidden="true" /> {m.l}
                </button>
              ))}
            </div>
          </div>
          <div>
            <label htmlFor="weight" className="label">
              Safety priority <span className="font-normal text-navy-500">({Math.round(weight * 100)}%)</span>
            </label>
            <input id="weight" type="range" min="0.3" max="0.95" step="0.05" value={weight} onChange={(e) => setWeight(Number(e.target.value))} className="mt-3 w-full" />
            <div className="flex justify-between text-[11px] text-navy-400">
              <span>Faster</span>
              <span>Safer</span>
            </div>
          </div>
        </div>
        <div className="mt-5 flex justify-end">
          <Button type="submit" size="lg" icon={Sparkles} loading={loading}>
            Find safe routes
          </Button>
        </div>
      </Card>

      <ErrorBanner message={error} onRetry={submit} />

      {loading && (
        <div className="grid gap-4 lg:grid-cols-[1.4fr_1fr]">
          <Skeleton className="h-[420px]" />
          <div className="space-y-3">
            <Skeleton className="h-32" />
            <Skeleton className="h-32" />
            <Skeleton className="h-32" />
          </div>
        </div>
      )}

      {!loading && !result && !error && (
        <EmptyState icon={RouteIcon} title="Plan a safer journey" message="Pick a start and destination. SAFE SENSE scores every stretch of each route and recommends the safer path." />
      )}

      {!loading && result && (
        <div className="grid gap-4 lg:grid-cols-[1.4fr_1fr]">
          <div className="space-y-3">
            <BaseMap center={DEMO_CENTER} zoom={14} className="h-[420px] w-full lg:h-[560px]" ariaLabel="Route map">
              <InvalidateOnResize />
              {result.routes
                .filter((r) => r.id !== selectedId)
                .map((r) => (
                  <Polyline key={r.id} positions={r.polyline} pathOptions={{ color: '#5f80b8', weight: 5, opacity: 0.55, dashArray: '8 8' }}
                    eventHandlers={{ click: () => setSelectedId(r.id) }}>
                    <LTooltip sticky>{r.name} · avg {r.avgScore}</LTooltip>
                  </Polyline>
                ))}
              {selected && (
                <>
                  <Polyline positions={selected.polyline} pathOptions={{ color: '#13203d', weight: 10, opacity: 0.25 }} />
                  {selected.segments.map((s, i) => (
                    <Polyline key={i} positions={s.coords} pathOptions={{ color: bandByKey(s.band).hex, weight: 6, opacity: 0.95 }}>
                      <LTooltip sticky>Safety {s.score}</LTooltip>
                    </Polyline>
                  ))}
                  {selected.riskySegments.map((r, i) => (
                    <CircleMarker key={i} center={[r.lat, r.lng]} radius={9} pathOptions={{ color: '#fff', weight: 2, fillColor: r.severity === 'HIGH' ? '#dc2626' : '#d97706', fillOpacity: 1 }}>
                      <Popup>
                        <p className="font-semibold">{r.severity === 'HIGH' ? 'High-risk stretch' : 'Caution stretch'} · {r.minScore}</p>
                        <p className="text-xs">{r.reason}</p>
                        <p className="text-xs text-navy-500">{formatDistance(r.lengthM)} long</p>
                      </Popup>
                    </CircleMarker>
                  ))}
                </>
              )}
              {selected && (
                <>
                  <Marker position={selected.polyline[0]} icon={pinIcon('#13a398', 'A')} />
                  <Marker position={selected.polyline[selected.polyline.length - 1]} icon={pinIcon('#13203d', 'B')} />
                </>
              )}
              <FitBounds points={fitPoints} />
            </BaseMap>
            <div className="flex flex-wrap items-center gap-3 text-xs text-navy-500">
              <span className="inline-flex items-center gap-1"><span className="h-2 w-5 rounded bg-safe-500" /> Relatively safe</span>
              <span className="inline-flex items-center gap-1"><span className="h-2 w-5 rounded bg-caution-500" /> Caution</span>
              <span className="inline-flex items-center gap-1"><span className="h-2 w-5 rounded bg-danger-500" /> High risk</span>
              <span>· Scored for {hourLabel(result.departureHour)} departure</span>
            </div>
            {result.note && <p className="rounded-xl bg-caution-50 px-3 py-2 text-xs text-caution-700">{result.note}</p>}
          </div>

          <div className="space-y-3">
            {result.routes.map((r) => {
              const active = r.id === selectedId;
              return (
                <button key={r.id} type="button" onClick={() => setSelectedId(r.id)} aria-pressed={active}
                  className={`w-full rounded-2xl border bg-white p-4 text-left shadow-card transition ${active ? 'border-teal-500 ring-2 ring-teal-100' : 'border-navy-100 hover:border-navy-300'}`}>
                  <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <p className="font-semibold text-navy-900">{r.name}</p>
                        {r.recommended && <Badge tone="success" icon={ShieldCheck}>Recommended</Badge>}
                      </div>
                      <p className="mt-1 flex items-center gap-3 text-sm text-navy-600">
                        <span className="inline-flex items-center gap-1"><Clock className="h-3.5 w-3.5" aria-hidden="true" /> {formatDuration(r.durationS)}</span>
                        <span>{formatDistance(r.distanceM)}</span>
                      </p>
                    </div>
                    <div className="text-center">
                      <ScorePill score={r.avgScore} />
                      <p className="mt-1 text-[10px] text-navy-400">avg</p>
                    </div>
                  </div>
                  <div className="mt-3 flex flex-wrap gap-2">
                    <BandBadge band={r.band}>{bandByKey(r.band).label}</BandBadge>
                    <Badge tone={r.minScore < 40 ? 'danger' : r.minScore < 70 ? 'warning' : 'success'}>Lowest {r.minScore}</Badge>
                    {r.highRiskCount > 0 && <Badge tone="danger" icon={AlertTriangle}>{r.highRiskCount} high-risk</Badge>}
                  </div>
                  <ul className="mt-3 space-y-1">
                    {r.reasons.map((reason, i) => (
                      <li key={i} className="text-xs text-navy-600">• {reason}</li>
                    ))}
                  </ul>
                </button>
              );
            })}

            {selected && (
              <Card className="bg-navy-900 text-white">
                <p className="flex items-center gap-2 font-semibold"><Navigation className="h-4 w-4 text-teal-300" aria-hidden="true" /> Ready to go?</p>
                <p className="mt-1 text-sm text-navy-200">Start a safe journey to share your live location with guardians while you travel.</p>
                {share?.id ? (
                  <div className="mt-3 rounded-xl bg-white p-3 text-navy-900">
                    <ShareLinkBox url={share.url} />
                  </div>
                ) : (
                  <div className="mt-3 flex flex-wrap gap-2">
                    <Button variant="primary" icon={Navigation} loading={starting} onClick={startJourney}>
                      Start safe journey
                    </Button>
                    <Button variant="secondary" icon={Moon} onClick={() => navigate('/app/journey', { state: { origin, destination } })}>
                      With Sleep Protection
                    </Button>
                  </div>
                )}
              </Card>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
