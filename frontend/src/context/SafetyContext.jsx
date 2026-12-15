import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { AlertOctagon, BellRing, Check, Copy, Loader2, MapPin, MicOff, Moon, Share2, ShieldCheck } from 'lucide-react';
import { Link } from 'react-router-dom';
import { errorMessage } from '../api/client.js';
import { guardianApi, journeyApi, shareApi, sosApi } from '../api/services.js';
import { DeliveryLines, PhoneActions, groupByGuardian } from '../components/AlertDelivery.jsx';
import { cacheGuardians, cachedGuardians, locationText, sosText } from '../utils/contact.js';
import Button from '../components/ui/Button.jsx';
import Modal from '../components/ui/Modal.jsx';
import { useAuth } from './AuthContext.jsx';
import { useToast } from './ToastContext.jsx';
import { getCurrentPosition } from '../hooks/useGeolocation.js';
import { useVoiceGuardian } from '../hooks/useVoiceGuardian.js';
import { useInterval, useNow } from '../hooks/useDebounce.js';
import { DEMO_CENTER } from '../utils/constants.js';
import { clockFromSeconds } from '../utils/format.js';

const SafetyContext = createContext(null);
const COUNTDOWN_SECONDS = 5;

const TRIGGER_TEXT = {
  MANUAL: 'SOS button',
  VOICE: 'Voice Guardian heard your safe word',
  SLEEP_NO_RESPONSE: 'No answer to a Sleep Protection check-in',
  ROUTE_DEVIATION: 'Journey left the expected route',
};

/**
 * Citizen-wide personal safety state: SOS flow (with 5 s cancel countdown), live location sharing,
 * the location broadcaster, Voice Guardian and Sleep Protection check-ins.
 */
export function SafetyProvider({ children }) {
  const { user } = useAuth();
  const toast = useToast();

  const [sos, setSos] = useState(null);
  const [sosStage, setSosStage] = useState('idle'); // idle | countdown | sending | sent | error
  const [countdown, setCountdown] = useState(COUNTDOWN_SECONDS);
  const [pendingTrigger, setPendingTrigger] = useState('MANUAL');
  const [sosError, setSosError] = useState('');
  const [failedPos, setFailedPos] = useState(null);
  const [share, setShare] = useState(null);
  const [journey, setJourney] = useState(null);
  const [locationDenied, setLocationDenied] = useState(false);
  const lastPos = useRef(null);
  const sendingRef = useRef(false);

  const journeyLive = Boolean(journey && !journey.endedAt && (journey.status === 'ACTIVE' || journey.status === 'ALERTED'));

  // ---------------------------------------------------------------- restore state
  const refresh = useCallback(async () => {
    const [s, j, alerts, circle] = await Promise.allSettled([shareApi.active(), journeyApi.active(), sosApi.mine(), guardianApi.list()]);
    if (circle.status === 'fulfilled') cacheGuardians(circle.value);
    if (s.status === 'fulfilled') setShare(s.value);
    if (j.status === 'fulfilled') setJourney(j.value);
    if (alerts.status === 'fulfilled') {
      const active = (alerts.value || []).find((a) => a.status === 'ACTIVE');
      setSos(active || null);
    }
  }, []);

  useEffect(() => {
    if (user) refresh();
  }, [user, refresh]);

  // ---------------------------------------------------------------- SOS
  const stageRef = useRef('idle');
  useEffect(() => {
    stageRef.current = sosStage;
  }, [sosStage]);

  const requestSos = useCallback(
    (trigger = 'MANUAL') => {
      if (sos) {
        setSosStage('sent');
        return;
      }
      if (stageRef.current === 'countdown' || stageRef.current === 'sending') return;
      stageRef.current = 'countdown';
      setPendingTrigger(trigger);
      setCountdown(COUNTDOWN_SECONDS);
      setSosError('');
      setSosStage('countdown');
    },
    [sos],
  );

  const sendSos = useCallback(async () => {
    if (sendingRef.current) return;
    sendingRef.current = true;
    setSosStage('sending');
    let pos = (await getCurrentPosition(6000)) || lastPos.current;
    let approximate = false;
    if (!pos) {
      pos = { lat: DEMO_CENTER.lat, lng: DEMO_CENTER.lng };
      approximate = true;
    }
    try {
      const alert = await sosApi.trigger({
        lat: pos.lat,
        lng: pos.lng,
        accuracyM: pos.accuracy ?? null,
        trigger: pendingTrigger === 'VOICE' ? 'VOICE' : 'MANUAL',
        message: approximate ? 'Emergency SOS. Location permission unavailable — position is approximate.' : undefined,
      });
      setSos(alert);
      setShare({ id: alert.shareSessionId, token: alert.trackingToken, url: alert.trackingUrl, purpose: 'SOS', active: true });
      setSosStage('sent');
      if (navigator.vibrate) navigator.vibrate([200, 100, 200]);
    } catch (e) {
      setFailedPos(approximate ? null : pos);
      setSosError(errorMessage(e, 'Could not send the SOS. Call 112 directly.'));
      setSosStage('error');
    } finally {
      sendingRef.current = false;
    }
  }, [pendingTrigger]);

  useEffect(() => {
    if (sosStage !== 'countdown') return undefined;
    if (countdown <= 0) {
      sendSos();
      return undefined;
    }
    const t = setTimeout(() => setCountdown((c) => c - 1), 1000);
    return () => clearTimeout(t);
  }, [sosStage, countdown, sendSos]);

  const cancelSos = useCallback(() => {
    setSosStage('idle');
    toast.info('SOS cancelled. No one was alerted.');
  }, [toast]);

  const resolveSos = useCallback(async () => {
    if (!sos) return;
    try {
      await sosApi.resolve(sos.id);
      setSos(null);
      setSosStage('idle');
      toast.success('Glad you are safe. Your guardians have been told.');
      refresh();
    } catch (e) {
      toast.error(errorMessage(e));
    }
  }, [sos, toast, refresh]);

  // ---------------------------------------------------------------- live sharing
  const startShare = useCallback(async (minutes = 60) => {
    const pos = (await getCurrentPosition(6000)) || lastPos.current;
    const s = await shareApi.start({ durationMinutes: minutes, lat: pos?.lat ?? null, lng: pos?.lng ?? null });
    setShare(s);
    if (!pos) setLocationDenied(true);
    return s;
  }, []);

  const stopShare = useCallback(async () => {
    if (!share) return;
    await shareApi.stop(share.id);
    setShare(null);
  }, [share]);

  // ---------------------------------------------------------------- location broadcaster
  const broadcasting = journeyLive || Boolean(share?.id && share?.active !== false);
  useEffect(() => {
    if (!broadcasting || !('geolocation' in navigator)) return undefined;
    const watchId = navigator.geolocation.watchPosition(
      (p) => {
        lastPos.current = { lat: p.coords.latitude, lng: p.coords.longitude, accuracy: p.coords.accuracy };
        setLocationDenied(false);
      },
      (err) => {
        if (err.code === 1) setLocationDenied(true);
      },
      { enableHighAccuracy: true, maximumAge: 5000, timeout: 20000 },
    );
    return () => navigator.geolocation.clearWatch(watchId);
  }, [broadcasting]);

  useInterval(
    async () => {
      const p = lastPos.current;
      if (!p) return;
      try {
        if (journeyLive) {
          const j = await journeyApi.location(journey.id, p.lat, p.lng);
          setJourney(j);
        } else if (share?.id) {
          await shareApi.location(share.id, p.lat, p.lng, p.accuracy);
        }
      } catch (e) {
        if (e.response?.status === 409 || e.response?.status === 404) setShare(null);
      }
    },
    broadcasting ? 5000 : null,
  );

  // ---------------------------------------------------------------- Sleep Protection polling
  useInterval(
    async () => {
      try {
        const j = await journeyApi.active();
        setJourney(j);
        if (j && j.status === 'ALERTED' && !sos) refresh();
        if (!j) refresh();
      } catch {
        /* transient */
      }
    },
    journeyLive ? 8000 : null,
  );

  const checkIn = useCallback(async () => {
    if (!journey) return;
    try {
      const j = await journeyApi.checkIn(journey.id);
      setJourney(j);
      toast.success('Checked in. Have a safe journey.');
    } catch (e) {
      toast.error(errorMessage(e));
    }
  }, [journey, toast]);

  // ---------------------------------------------------------------- Voice Guardian
  const voice = useVoiceGuardian({
    enabled: Boolean(user?.voiceGuardianEnabled && user?.safeWord),
    safeWord: user?.safeWord,
    onDetected: () => {
      toast.warning('Safe word heard — starting SOS. Cancel within 5 seconds if this was a mistake.');
      requestSos('VOICE');
    },
  });

  const value = useMemo(
    () => ({
      sos,
      sosStage,
      requestSos,
      resolveSos,
      share,
      startShare,
      stopShare,
      journey,
      setJourney,
      journeyLive,
      checkIn,
      refresh,
      voice,
      locationDenied,
      lastPosition: lastPos,
    }),
    [sos, sosStage, requestSos, resolveSos, share, startShare, stopShare, journey, journeyLive, checkIn, refresh, voice, locationDenied],
  );

  return (
    <SafetyContext.Provider value={value}>
      {sos && sosStage === 'idle' && (
        <div className="sticky top-0 z-[900] flex items-center justify-between gap-3 bg-danger-600 px-4 py-2.5 text-sm text-white shadow-sos" role="alert">
          <span className="flex min-w-0 items-center gap-2 font-medium">
            <AlertOctagon className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span className="truncate">SOS active — guardians alerted and following your location.</span>
          </span>
          <span className="flex shrink-0 gap-2">
            <button type="button" onClick={() => setSosStage('sent')} className="rounded-lg bg-white/15 px-2.5 py-1 font-semibold hover:bg-white/25">
              Details
            </button>
            <button type="button" onClick={resolveSos} className="rounded-lg bg-white px-2.5 py-1 font-semibold text-danger-700 hover:bg-danger-50">
              I'm safe
            </button>
          </span>
        </div>
      )}
      {children}
      <SosModal
        stage={sosStage}
        countdown={countdown}
        trigger={pendingTrigger}
        sos={sos}
        error={sosError}
        failedPos={failedPos}
        onCancel={cancelSos}
        onSendNow={() => setCountdown(0)}
        onRetry={sendSos}
        onClose={() => setSosStage('idle')}
        onResolve={resolveSos}
      />
      <CheckInModal journey={journeyLive && journey?.status === 'ACTIVE' ? journey : null} onCheckIn={checkIn} />
      {voice.status === 'denied' && user?.voiceGuardianEnabled && (
        <div className="fixed bottom-24 left-3 z-[800] flex max-w-xs items-start gap-2 rounded-xl border border-caution-500/30 bg-white p-3 text-xs text-navy-700 shadow-lift md:bottom-6">
          <MicOff className="mt-0.5 h-4 w-4 shrink-0 text-caution-600" aria-hidden="true" />
          <span>Voice Guardian can't use the microphone. Allow mic access in your browser, or turn it off in Profile.</span>
        </div>
      )}
    </SafetyContext.Provider>
  );
}

export function useSafety() {
  const ctx = useContext(SafetyContext);
  if (!ctx) throw new Error('useSafety must be used inside SafetyProvider');
  return ctx;
}

// ------------------------------------------------------------------ overlays

function SosModal({ stage, countdown, trigger, sos, error, failedPos, onCancel, onSendNow, onRetry, onClose, onResolve }) {
  const { user } = useAuth();
  const [copied, setCopied] = useState(false);
  const open = stage === 'countdown' || stage === 'sending' || stage === 'sent' || stage === 'error';
  if (!open) return null;

  const copy = async () => {
    try {
      await navigator.clipboard.writeText(sos.trackingUrl);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      /* clipboard blocked */
    }
  };
  const shareLink = async () => {
    if (navigator.share) {
      try {
        await navigator.share({ title: 'SOS — live location', text: 'I need help. Follow my live location:', url: sos.trackingUrl });
      } catch {
        /* user cancelled */
      }
    } else copy();
  };

  if (stage === 'countdown') {
    return (
      <Modal open onClose={onCancel} dismissible={false} tone="danger" title="Sending SOS" description={TRIGGER_TEXT[trigger]} size="sm">
        <div className="flex flex-col items-center py-4 text-center">
          <div className="relative mb-4 flex h-32 w-32 items-center justify-center">
            <span className="absolute inset-0 animate-pulse-ring rounded-full bg-danger-500/40" aria-hidden="true" />
            <span className="relative flex h-28 w-28 items-center justify-center rounded-full bg-danger-600 text-5xl font-bold text-white shadow-sos" aria-live="assertive">
              {countdown}
            </span>
          </div>
          <p className="text-sm text-navy-600">Your location will be shared with your Guardian Circle in {countdown} second{countdown === 1 ? '' : 's'}.</p>
          <div className="mt-5 grid w-full grid-cols-2 gap-2">
            <Button variant="secondary" size="lg" onClick={onCancel} data-autofocus>
              Cancel
            </Button>
            <Button variant="danger" size="lg" onClick={onSendNow}>
              Send now
            </Button>
          </div>
        </div>
      </Modal>
    );
  }
  if (stage === 'sending') {
    return (
      <Modal open dismissible={false} tone="danger" title="Sending SOS" size="sm">
        <div className="flex flex-col items-center gap-3 py-8 text-center">
          <Loader2 className="h-10 w-10 animate-spin text-danger-600" aria-hidden="true" />
          <p className="text-sm text-navy-600">Capturing your location and alerting your guardians…</p>
        </div>
      </Modal>
    );
  }
  if (stage === 'error') {
    return (
      <Modal open onClose={onClose} tone="danger" title="SOS could not be sent" size="sm"
        footer={<><Button variant="secondary" onClick={onClose}>Close</Button><Button variant="danger" onClick={onRetry}>Try again</Button></>}>
        <p className="py-2 text-sm text-navy-700">{error}</p>
        <a href="tel:112" className="mt-2 flex items-center justify-center gap-2 rounded-xl bg-danger-50 px-4 py-3 font-semibold text-danger-700">
          Call 112 (emergency)
        </a>
        {cachedGuardians().length > 0 && (
          <div className="mt-4">
            <p className="label">Message your guardians from this phone</p>
            <ul className="space-y-3">
              {cachedGuardians().map((g) => (
                <li key={g.id ?? g.phone}>
                  <p className="mb-1 text-sm font-semibold text-navy-900">{g.name}</p>
                  <PhoneActions phone={g.phone} compact
                    text={failedPos ? locationText(failedPos.lat, failedPos.lng, user?.fullName) : `SOS! ${user?.fullName ? `This is ${user.fullName}. ` : ''}I need help. Please call me now.`} />
                </li>
              ))}
            </ul>
          </div>
        )}
      </Modal>
    );
  }
  // sent
  return <SosSent sos={sos} copied={copied} onCopy={copy} onShare={shareLink} onClose={onClose} onResolve={onResolve} />;
}

/** After an SOS: who was reached on which channel, plus one-tap WhatsApp / SMS / Call from this phone. */
function SosSent({ sos, copied, onCopy, onShare, onClose, onResolve }) {
  const { user } = useAuth();
  const [circle, setCircle] = useState(null);

  useEffect(() => {
    guardianApi.list().then((l) => {
      setCircle(l);
      cacheGuardians(l);
    }).catch(() => setCircle(cachedGuardians()));
  }, []);

  const groups = groupByGuardian(sos?.deliveries);
  const byId = new Map(groups.map((g) => [g.id, g]));
  const rows = (circle || []).map((g) => ({ ...g, lines: byId.get(g.id)?.lines || [] }));
  // guardians that were alerted but are no longer in the list (removed meanwhile)
  for (const g of groups) if (!rows.find((r) => r.id === g.id)) rows.push({ id: g.id, name: g.name, phone: g.phone, lines: g.lines });
  const total = rows.length;
  const reached = sos?.notifiedCount ?? 0;
  const text = sos?.trackingUrl ? sosText(sos.trackingUrl, user?.fullName) : '';
  const fresh = (sos?.deliveries || []).length > 0;

  return (
    <Modal open onClose={onClose} title="SOS sent" description="Your guardians can follow your live location until you mark yourself safe." size="md"
      footer={<><Button variant="secondary" onClick={onClose}>Keep SOS active</Button><Button icon={ShieldCheck} onClick={onResolve}>I'm safe — end SOS</Button></>}>
      <div className="space-y-4">
        <div className="flex items-center gap-3 rounded-2xl bg-danger-50 p-3 text-danger-700">
          <BellRing className="h-6 w-6 shrink-0" aria-hidden="true" />
          <div className="text-sm">
            {circle && total === 0 ? (
              <p className="font-semibold">No guardians to alert yet</p>
            ) : fresh ? (
              <p className="font-semibold">{reached} of {total} guardian{total === 1 ? '' : 's'} reached automatically</p>
            ) : (
              <p className="font-semibold">Your guardians were alerted when this SOS started</p>
            )}
            <p className="text-danger-700/80">If it's urgent, also message them from your phone below.</p>
          </div>
        </div>

        {sos?.trackingUrl && (
          <div>
            <p className="label">Live tracking link</p>
            <div className="flex gap-2">
              <input readOnly value={sos.trackingUrl} className="input font-mono text-xs" aria-label="Tracking link" onFocus={(e) => e.target.select()} />
              <Button variant="secondary" size="icon" onClick={onCopy} aria-label="Copy link">
                {copied ? <Check className="h-4 w-4 text-safe-600" /> : <Copy className="h-4 w-4" />}
              </Button>
              <Button variant="secondary" size="icon" onClick={onShare} aria-label="Share link">
                <Share2 className="h-4 w-4" />
              </Button>
            </div>
          </div>
        )}

        {!circle && <div className="flex items-center gap-2 text-sm text-navy-500"><Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" /> Loading your guardians…</div>}
        {rows.length > 0 && (
          <div>
            <p className="label">Your guardians</p>
            <ul className="divide-y divide-navy-100 rounded-xl border border-navy-100">
              {rows.map((g) => (
                <li key={g.id ?? g.name} className="space-y-2 px-3 py-3">
                  <p className="font-semibold text-navy-900">{g.name}</p>
                  <DeliveryLines lines={g.lines} />
                  {g.phone && text && <PhoneActions phone={g.phone} text={text} compact />}
                </li>
              ))}
            </ul>
          </div>
        )}
        {circle && total === 0 && (
          <p className="text-sm text-navy-500">
            <Link to="/app/guardians" className="font-semibold text-teal-700 underline" onClick={onClose}>Add your Guardian Circle</Link> so someone is alerted next time.
            Meanwhile, share the tracking link above.
          </p>
        )}
        <a href="tel:112" className="flex items-center justify-center gap-2 rounded-xl border border-danger-500/30 px-4 py-2.5 text-sm font-semibold text-danger-700 hover:bg-danger-50">
          <MapPin className="h-4 w-4" aria-hidden="true" /> In immediate danger? Call 112
        </a>
      </div>
    </Modal>
  );
}

/** "Are you awake and safe?" prompt for Sleep Protection, with countdown to the server deadline. */
function CheckInModal({ journey, onCheckIn }) {
  const now = useNow(1000);
  const pending = journey?.pendingCheckSince && journey?.checkDeadline;
  const audioRef = useRef(null);

  useEffect(() => {
    if (!pending) return undefined;
    if (navigator.vibrate) navigator.vibrate([400, 200, 400, 200, 400]);
    let ctx;
    let interval;
    try {
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      if (AudioCtx) {
        ctx = new AudioCtx();
        const beep = () => {
          const o = ctx.createOscillator();
          const g = ctx.createGain();
          o.frequency.value = 880;
          g.gain.value = 0.08;
          o.connect(g);
          g.connect(ctx.destination);
          o.start();
          o.stop(ctx.currentTime + 0.25);
        };
        beep();
        interval = setInterval(beep, 2000);
      }
    } catch {
      /* audio blocked until user interaction */
    }
    audioRef.current = ctx;
    return () => {
      if (interval) clearInterval(interval);
      if (ctx && ctx.close) ctx.close().catch(() => {});
    };
  }, [pending]);

  if (!pending) return null;
  const remaining = Math.max(0, Math.round((new Date(journey.checkDeadline).getTime() - now) / 1000));
  return (
    <Modal open dismissible={false} title="Are you awake and safe?" description={`Sleep Protection · journey to ${journey.destName}`} size="sm">
      <div className="flex flex-col items-center py-3 text-center">
        <span className="mb-3 flex h-16 w-16 items-center justify-center rounded-2xl bg-navy-900 text-teal-300">
          <Moon className="h-8 w-8" aria-hidden="true" />
        </span>
        <p className="text-sm text-navy-600">If you don't answer, your guardians will be alerted automatically in</p>
        <p className="my-2 text-4xl font-bold tabular-nums text-danger-600" aria-live="polite">{clockFromSeconds(remaining)}</p>
        <Button size="lg" className="mt-2 w-full" icon={ShieldCheck} onClick={onCheckIn} data-autofocus>
          I'm awake and safe
        </Button>
      </div>
    </Modal>
  );
}
