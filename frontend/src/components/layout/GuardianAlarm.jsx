import { useCallback, useEffect, useRef, useState } from 'react';
import { MapPin, Phone, Siren } from 'lucide-react';
import { notificationApi } from '../../api/services.js';
import { useInterval } from '../../hooks/useDebounce.js';
import Modal from '../ui/Modal.jsx';
import Button from '../ui/Button.jsx';

const FRESH_MS = 2 * 60 * 60 * 1000;
const SEEN_KEY = 'ss_seen_sos';

function seenIds() {
  try {
    return new Set(JSON.parse(sessionStorage.getItem(SEEN_KEY) || '[]'));
  } catch {
    return new Set();
  }
}

function markSeen(id) {
  try {
    const s = seenIds();
    s.add(id);
    sessionStorage.setItem(SEEN_KEY, JSON.stringify([...s].slice(-50)));
  } catch {
    /* storage unavailable */
  }
}

/**
 * For guardians who use SAFE SENSE: when someone in whose circle they are raises an SOS, take over the
 * screen with an alarm (sound, vibration, system notification) and a button to open the live location.
 */
export default function GuardianAlarm() {
  const [alarm, setAlarm] = useState(null);
  const audio = useRef(null);

  const check = useCallback(async () => {
    try {
      const page = await notificationApi.list(0, 5);
      const seen = seenIds();
      const hit = (page.content || []).find((n) => n.type === 'SOS_ALERT' && !n.read && !seen.has(n.id)
        && Date.now() - new Date(n.createdAt).getTime() < FRESH_MS);
      if (hit) setAlarm((a) => a || hit);
    } catch {
      /* offline or logged out */
    }
  }, []);

  useEffect(() => {
    check();
  }, [check]);
  useInterval(check, alarm ? null : 15000);

  // sound + vibration + system notification while the alarm is showing
  useEffect(() => {
    if (!alarm) return undefined;
    if (navigator.vibrate && navigator.userActivation?.hasBeenActive) navigator.vibrate([500, 200, 500, 200, 500]);
    try {
      if ('Notification' in window && Notification.permission === 'granted') {
        // eslint-disable-next-line no-new
        new Notification(alarm.title, { body: alarm.message, tag: `sos-${alarm.id}`, requireInteraction: true });
      }
    } catch {
      /* not supported */
    }
    let ctx;
    let timer;
    try {
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      // browsers only allow sound after the person has interacted with the page
      if (AudioCtx && navigator.userActivation?.hasBeenActive !== false) {
        ctx = new AudioCtx();
        audio.current = ctx;
        const siren = () => {
          const o = ctx.createOscillator();
          const g = ctx.createGain();
          o.type = 'square';
          o.frequency.setValueAtTime(880, ctx.currentTime);
          o.frequency.linearRampToValueAtTime(660, ctx.currentTime + 0.45);
          g.gain.setValueAtTime(0.08, ctx.currentTime);
          o.connect(g);
          g.connect(ctx.destination);
          o.start();
          o.stop(ctx.currentTime + 0.5);
        };
        siren();
        timer = setInterval(siren, 1200);
      }
    } catch {
      /* audio blocked until the user interacts */
    }
    return () => {
      clearInterval(timer);
      if (ctx) ctx.close().catch(() => {});
    };
  }, [alarm]);

  if (!alarm) return null;

  const acknowledge = () => {
    markSeen(alarm.id);
    notificationApi.read(alarm.id).catch(() => {});
    setAlarm(null);
  };
  const phone = (alarm.message || '').match(/\+?\d[\d ()-]{7,}\d/)?.[0];

  return (
    <Modal open onClose={acknowledge} tone="danger" title={alarm.title} description="Someone in your care raised an SOS." size="sm"
      footer={<Button variant="secondary" onClick={acknowledge}>I've seen it</Button>}>
      <div className="space-y-4">
        <div className="flex items-start gap-3 rounded-2xl bg-danger-50 p-3 text-danger-700">
          <Siren className="mt-0.5 h-6 w-6 shrink-0 animate-pulse" aria-hidden="true" />
          <p className="text-sm">{alarm.message}</p>
        </div>
        {alarm.link && (
          <a href={alarm.link} onClick={acknowledge}
            className="flex items-center justify-center gap-2 rounded-xl bg-danger-600 px-4 py-3 font-semibold text-white hover:bg-danger-700">
            <MapPin className="h-5 w-5" aria-hidden="true" /> Open live location
          </a>
        )}
        <div className="grid gap-2 sm:grid-cols-2">
          {phone && (
            <a href={`tel:${phone.replace(/[^+\d]/g, '')}`}
              className="flex items-center justify-center gap-2 rounded-xl border border-navy-200 px-4 py-2.5 text-sm font-semibold text-navy-800 hover:bg-navy-50">
              <Phone className="h-4 w-4" aria-hidden="true" /> Call them
            </a>
          )}
          <a href="tel:112" className="flex items-center justify-center gap-2 rounded-xl border border-danger-500/30 px-4 py-2.5 text-sm font-semibold text-danger-700 hover:bg-danger-50">
            <Phone className="h-4 w-4" aria-hidden="true" /> Call 112
          </a>
        </div>
      </div>
    </Modal>
  );
}
