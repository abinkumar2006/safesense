import { useState } from 'react';
import { Check, Copy, Radio, Share2, StopCircle } from 'lucide-react';
import Button from './ui/Button.jsx';
import Modal from './ui/Modal.jsx';
import { useSafety } from '../context/SafetyContext.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { errorMessage } from '../api/client.js';
import { formatTime } from '../utils/format.js';

const DURATIONS = [15, 30, 60, 120];

/** Start/stop live location sharing and copy the public tracking link. */
export function ShareLiveModal({ open, onClose }) {
  const { share, startShare, stopShare, locationDenied } = useSafety();
  const toast = useToast();
  const [minutes, setMinutes] = useState(60);
  const [busy, setBusy] = useState(false);

  const start = async () => {
    setBusy(true);
    try {
      await startShare(minutes);
      toast.success('Live location sharing started. Guardians with an account were notified.');
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };
  const stop = async () => {
    setBusy(true);
    try {
      await stopShare();
      toast.info('Live location sharing stopped.');
      onClose();
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal open={open} onClose={onClose} title="Share live location" description="Anyone with the link can follow you on a map until it expires or you stop." size="sm">
      {share?.active !== false && share?.id ? (
        <div className="space-y-4">
          <ShareLinkBox url={share.url} />
          {share.expiresAt && <p className="text-xs text-navy-500">Active until {formatTime(share.expiresAt)}{share.purpose === 'SOS' ? ' · emergency share' : ''}</p>}
          {locationDenied && (
            <p className="rounded-xl bg-caution-50 p-3 text-xs text-caution-700">Location permission is blocked, so guardians may only see your last known position.</p>
          )}
          {share.purpose !== 'SOS' && (
            <Button variant="secondary" className="w-full" icon={StopCircle} loading={busy} onClick={stop}>
              Stop sharing
            </Button>
          )}
        </div>
      ) : (
        <div className="space-y-4">
          <div>
            <p className="label">Share for</p>
            <div className="grid grid-cols-4 gap-2" role="radiogroup" aria-label="Duration">
              {DURATIONS.map((d) => (
                <button
                  key={d}
                  type="button"
                  role="radio"
                  aria-checked={minutes === d}
                  onClick={() => setMinutes(d)}
                  className={`rounded-xl border py-2 text-sm font-medium ${minutes === d ? 'border-teal-500 bg-teal-50 text-teal-800' : 'border-navy-200 text-navy-700 hover:bg-navy-50'}`}
                >
                  {d < 60 ? `${d}m` : `${d / 60}h`}
                </button>
              ))}
            </div>
          </div>
          <Button className="w-full" size="lg" icon={Radio} loading={busy} onClick={start}>
            Start sharing
          </Button>
        </div>
      )}
    </Modal>
  );
}

export function ShareLinkBox({ url }) {
  const [copied, setCopied] = useState(false);
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(url);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      /* clipboard blocked */
    }
  };
  const share = async () => {
    if (navigator.share) {
      try {
        await navigator.share({ title: 'My live location', text: 'Follow my live location on SAFE SENSE:', url });
      } catch {
        /* cancelled */
      }
    } else copy();
  };
  return (
    <div>
      <p className="label">Tracking link</p>
      <div className="flex gap-2">
        <input readOnly value={url || ''} className="input font-mono text-xs" aria-label="Tracking link" onFocus={(e) => e.target.select()} />
        <Button variant="secondary" size="icon" onClick={copy} aria-label="Copy link">
          {copied ? <Check className="h-4 w-4 text-safe-600" /> : <Copy className="h-4 w-4" />}
        </Button>
        <Button variant="secondary" size="icon" onClick={share} aria-label="Share link">
          <Share2 className="h-4 w-4" />
        </Button>
      </div>
      <a href={url} target="_blank" rel="noreferrer" className="mt-1.5 inline-block text-xs font-semibold text-teal-700 hover:underline">
        Open tracking page
      </a>
    </div>
  );
}
