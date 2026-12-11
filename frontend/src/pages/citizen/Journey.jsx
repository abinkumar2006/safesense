import { useEffect, useMemo, useState } from 'react';
import { useLocation } from 'react-router-dom';
import { Marker, Polyline } from 'react-leaflet';
import { AlertOctagon, BedDouble, CheckCircle2, Clock, Flag, FlaskConical, Moon, Route as RouteIcon, ShieldCheck, StopCircle } from 'lucide-react';
import Card, { CardHeader } from '../../components/ui/Card.jsx';
import Button from '../../components/ui/Button.jsx';
import Badge from '../../components/ui/Badge.jsx';
import Field from '../../components/ui/Field.jsx';
import PlaceSearch from '../../components/PlaceSearch.jsx';
import BaseMap, { FitBounds, InvalidateOnResize, meIcon, pinIcon } from '../../components/map/BaseMap.jsx';
import { ShareLinkBox } from '../../components/ShareLive.jsx';
import { useSafety } from '../../context/SafetyContext.jsx';
import { useToast } from '../../context/ToastContext.jsx';
import { useNow } from '../../hooks/useDebounce.js';
import { getCurrentPosition } from '../../hooks/useGeolocation.js';
import { journeyApi } from '../../api/services.js';
import { errorMessage, fieldErrors } from '../../api/client.js';
import { clockFromSeconds, formatDistance, formatTime, toLocalInputValue } from '../../utils/format.js';
import { DEMO_CENTER } from '../../utils/constants.js';

const INTERVALS = [
  { v: 60, l: 'Every 1 min (demo)' },
  { v: 300, l: 'Every 5 min' },
  { v: 600, l: 'Every 10 min' },
  { v: 900, l: 'Every 15 min' },
  { v: 1800, l: 'Every 30 min' },
];
const TIMEOUTS = [
  { v: 60, l: '1 minute' },
  { v: 120, l: '2 minutes' },
  { v: 300, l: '5 minutes' },
];
const THRESHOLDS = [300, 500, 1000, 2000];

/** Sleep Protection Mode: periodic check-ins + route deviation monitoring for night travel. */
export default function Journey() {
  const { journey, setJourney, refresh } = useSafety();
  const live = journey && !journey.endedAt && (journey.status === 'ACTIVE' || journey.status === 'ALERTED');
  return (
    <div className="space-y-5">
      <div>
        <h1 className="page-title flex items-center gap-2"><Moon className="h-6 w-6 text-teal-600" aria-hidden="true" /> Sleep Protection</h1>
        <p className="muted">For cab and bus rides at night: we check in on you and alert your guardians if you don't answer or the route changes.</p>
      </div>
      {live ? <ActiveJourney journey={journey} setJourney={setJourney} refresh={refresh} /> : <StartJourney onStarted={setJourney} />}
    </div>
  );
}

function StartJourney({ onStarted }) {
  const toast = useToast();
  const location = useLocation();
  const [origin, setOrigin] = useState(location.state?.origin || null);
  const [destination, setDestination] = useState(location.state?.destination || null);
  const [arrival, setArrival] = useState(toLocalInputValue(Date.now() + 40 * 60000));
  const [interval, setIntervalSec] = useState(600);
  const [timeout, setTimeoutSec] = useState(120);
  const [threshold, setThreshold] = useState(500);
  const [errors, setErrors] = useState({});
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (origin) return;
    getCurrentPosition(6000).then((p) => {
      setOrigin(p ? { lat: p.lat, lng: p.lng, label: 'My location' } : { lat: DEMO_CENTER.lat, lng: DEMO_CENTER.lng, label: DEMO_CENTER.label });
    });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const start = async (e) => {
    e.preventDefault();
    const errs = {};
    if (!origin) errs.origin = 'Choose where you are starting';
    if (!destination) errs.destination = 'Choose your destination';
    if (!arrival || new Date(arrival) <= new Date()) errs.arrival = 'Expected arrival must be in the future';
    setErrors(errs);
    if (Object.keys(errs).length) return;
    setBusy(true);
    try {
      const j = await journeyApi.start({
        origin: { lat: origin.lat, lng: origin.lng, label: origin.label },
        destination: { lat: destination.lat, lng: destination.lng, label: destination.label },
        expectedArrival: new Date(arrival).toISOString(),
        checkInIntervalSec: interval,
        responseTimeoutSec: timeout,
        deviationThresholdM: threshold,
      });
      onStarted(j);
      toast.success('Sleep Protection is on. Rest easy — we will check in on you.');
    } catch (err) {
      setErrors(fieldErrors(err));
      toast.error(errorMessage(err, 'Could not start Sleep Protection'));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="grid gap-5 lg:grid-cols-[1.3fr_1fr]">
      <Card as="form" onSubmit={start} noValidate>
        <CardHeader title="Plan your protected journey" icon={RouteIcon} />
        <div className="space-y-4">
          <PlaceSearch label="From" value={origin} onChange={setOrigin} error={errors.origin} />
          <PlaceSearch label="To" value={destination} onChange={setDestination} error={errors.destination} near={origin || DEMO_CENTER} allowMyLocation={false} />
          <Field label="Expected arrival" type="datetime-local" value={arrival} onChange={(e) => setArrival(e.target.value)} error={errors.arrival}
            hint="If you haven't arrived 10 minutes after this, we check in sooner." required />
          <div className="grid gap-4 sm:grid-cols-3">
            <Field as="select" label="Check in" value={interval} onChange={(e) => setIntervalSec(Number(e.target.value))}>
              {INTERVALS.map((o) => <option key={o.v} value={o.v}>{o.l}</option>)}
            </Field>
            <Field as="select" label="Answer within" value={timeout} onChange={(e) => setTimeoutSec(Number(e.target.value))}>
              {TIMEOUTS.map((o) => <option key={o.v} value={o.v}>{o.l}</option>)}
            </Field>
            <Field as="select" label="Off-route alert" value={threshold} onChange={(e) => setThreshold(Number(e.target.value))}>
              {THRESHOLDS.map((t) => <option key={t} value={t}>Beyond {formatDistance(t)}</option>)}
            </Field>
          </div>
          <Button type="submit" size="lg" icon={BedDouble} loading={busy} className="w-full">
            Start Sleep Protection
          </Button>
        </div>
      </Card>
      <Card className="bg-navy-900 text-white">
        <h2 className="font-semibold">How it works</h2>
        <ol className="mt-3 space-y-3 text-sm text-navy-100">
          <li className="flex gap-3"><span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-teal-500 text-xs font-bold text-navy-950">1</span> Your guardians get a live tracking link for the journey.</li>
          <li className="flex gap-3"><span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-teal-500 text-xs font-bold text-navy-950">2</span> We ask "Are you awake and safe?" at your chosen interval — with sound and vibration.</li>
          <li className="flex gap-3"><span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-teal-500 text-xs font-bold text-navy-950">3</span> No answer in time, or the vehicle goes off the expected route? SOS is raised automatically.</li>
          <li className="flex gap-3"><span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-teal-500 text-xs font-bold text-navy-950">4</span> Arrive within 150 m of your destination and the journey ends by itself.</li>
        </ol>
        <p className="mt-4 text-xs text-navy-300">Check-ins run on the server, so protection continues even if your phone screen is off.</p>
      </Card>
    </div>
  );
}

function ActiveJourney({ journey, setJourney, refresh }) {
  const toast = useToast();
  const now = useNow(1000);
  const [busy, setBusy] = useState('');

  const nextIn = journey.nextCheckInAt ? Math.max(0, Math.round((new Date(journey.nextCheckInAt).getTime() - now) / 1000)) : null;
  const deadlineIn = journey.checkDeadline ? Math.max(0, Math.round((new Date(journey.checkDeadline).getTime() - now) / 1000)) : null;
  const pos = journey.lastLat != null ? [journey.lastLat, journey.lastLng] : null;
  const route = journey.route || [];
  const fit = useMemo(() => [...(route.length ? [route[0], route[route.length - 1]] : []), ...(pos ? [pos] : [])], [route, pos]);
  const deviationPct = Math.min(100, Math.round(((journey.lastDeviationM || 0) / journey.deviationThresholdM) * 100));
  const alerted = journey.status === 'ALERTED';

  const act = async (key, fn, msg) => {
    setBusy(key);
    try {
      const j = await fn();
      setJourney(j);
      if (msg) toast.success(msg);
      if (j.status !== 'ACTIVE') refresh();
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusy('');
    }
  };

  /** Demo helper: a point ~1.2 km to the side of the route's midpoint. */
  const offRoutePoint = () => {
    const mid = route[Math.floor(route.length / 2)] || [journey.originLat, journey.originLng];
    const end = route[route.length - 1] || [journey.destLat, journey.destLng];
    const dLat = end[0] - mid[0];
    const dLng = end[1] - mid[1];
    const len = Math.hypot(dLat, dLng) || 1;
    const meters = Math.max(1200, journey.deviationThresholdM * 2);
    return [mid[0] + (-dLng / len) * (meters / 111320), mid[1] + (dLat / len) * (meters / 111320)];
  };

  return (
    <div className="grid gap-5 lg:grid-cols-[1.4fr_1fr]">
      <div className="space-y-4">
        {alerted && (
          <div className="rounded-2xl bg-danger-600 p-4 text-white shadow-sos" role="alert">
            <p className="flex items-center gap-2 font-semibold"><AlertOctagon className="h-5 w-5" aria-hidden="true" /> SOS raised automatically</p>
            <p className="mt-1 text-sm text-white/85">{journey.alertReason} Your guardians have been alerted and can follow your live location.</p>
          </div>
        )}
        <BaseMap center={pos ? { lat: pos[0], lng: pos[1] } : { lat: journey.originLat, lng: journey.originLng }} zoom={14} className="h-[360px] w-full lg:h-[480px]" ariaLabel="Journey map">
          <InvalidateOnResize />
          {route.length > 1 && <Polyline positions={route} pathOptions={{ color: '#13a398', weight: 6, opacity: 0.8 }} />}
          <Marker position={[journey.destLat, journey.destLng]} icon={pinIcon('#13203d', '⚑')} />
          {pos && <Marker position={pos} icon={meIcon()} />}
          <FitBounds points={fit} />
        </BaseMap>
      </div>

      <div className="space-y-4">
        <Card>
          <div className="flex items-start justify-between gap-2">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wider text-navy-400">Heading to</p>
              <p className="flex items-center gap-1.5 font-semibold text-navy-900"><Flag className="h-4 w-4 text-teal-600" aria-hidden="true" /> {journey.destName}</p>
              <p className="mt-0.5 text-xs text-navy-500">Expected by {formatTime(journey.expectedArrival)}</p>
            </div>
            <Badge tone={alerted ? 'danger' : 'success'} icon={alerted ? AlertOctagon : ShieldCheck}>{alerted ? 'Alerted' : 'Protected'}</Badge>
          </div>

          {!alerted && (
            <div className="mt-4 grid grid-cols-2 gap-3">
              <div className="rounded-xl bg-navy-50 p-3">
                <p className="flex items-center gap-1 text-xs text-navy-500"><Clock className="h-3.5 w-3.5" aria-hidden="true" /> {deadlineIn != null ? 'Answer within' : 'Next check-in'}</p>
                <p className={`mt-1 text-2xl font-bold tabular-nums ${deadlineIn != null ? 'text-danger-600' : 'text-navy-900'}`}>
                  {clockFromSeconds(deadlineIn != null ? deadlineIn : nextIn)}
                </p>
              </div>
              <div className="rounded-xl bg-navy-50 p-3">
                <p className="text-xs text-navy-500">Off-route distance</p>
                <p className="mt-1 text-2xl font-bold tabular-nums text-navy-900">{formatDistance(journey.lastDeviationM || 0)}</p>
                <div className="mt-1 h-1.5 overflow-hidden rounded-full bg-navy-200" aria-hidden="true">
                  <div className={`h-full rounded-full ${deviationPct > 75 ? 'bg-danger-500' : deviationPct > 40 ? 'bg-caution-500' : 'bg-safe-500'}`} style={{ width: `${deviationPct}%` }} />
                </div>
                <p className="mt-0.5 text-[10px] text-navy-400">Alert beyond {formatDistance(journey.deviationThresholdM)}</p>
              </div>
            </div>
          )}

          <div className="mt-4 flex flex-col gap-2">
            {!alerted && (
              <Button icon={CheckCircle2} loading={busy === 'checkin'} onClick={() => act('checkin', () => journeyApi.checkIn(journey.id), "Checked in — you're safe.")}>
                I'm awake and safe
              </Button>
            )}
            <Button variant="secondary" icon={StopCircle} loading={busy === 'end'} onClick={() => act('end', () => journeyApi.end(journey.id), 'Journey ended.')}>
              {alerted ? 'Close journey' : "I've arrived — end journey"}
            </Button>
          </div>
        </Card>

        {journey.trackingUrl && (
          <Card>
            <CardHeader title="Guardian tracking link" subtitle="Guardians with an account already received it." />
            <ShareLinkBox url={journey.trackingUrl} />
          </Card>
        )}

        {!alerted && (
          <Card className="border-dashed">
            <CardHeader title="Demo controls" subtitle="Simulate movement to test the safety checks from a desk." icon={FlaskConical} />
            <div className="grid gap-2 sm:grid-cols-2">
              <Button variant="secondary" size="sm" loading={busy === 'off'}
                onClick={() => act('off', () => { const p = offRoutePoint(); return journeyApi.location(journey.id, p[0], p[1]); })}>
                Go off-route
              </Button>
              <Button variant="secondary" size="sm" loading={busy === 'arrive'}
                onClick={() => act('arrive', () => journeyApi.location(journey.id, journey.destLat, journey.destLng), 'Arrived — journey complete.')}>
                Arrive at destination
              </Button>
            </div>
            <p className="mt-2 text-xs text-navy-500">With a 1-minute check-in, ignore the prompt to see the no-response SOS.</p>
          </Card>
        )}
      </div>
    </div>
  );
}
