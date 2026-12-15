import { Check, Mail, MessageCircle, MessageSquare, Minus, Phone, Send, Smartphone, X } from 'lucide-react';
import { CHANNEL_LABEL, smsHref, telHref, whatsappHref } from '../utils/contact.js';

const CHANNEL_ICON = {
  IN_APP: Smartphone,
  TELEGRAM: Send,
  EMAIL: Mail,
  WHATSAPP: MessageCircle,
  SMS: MessageSquare,
};

/** One line per channel: ✓ sent, ✗ failed, – skipped, each with the reason. */
export function DeliveryLines({ lines }) {
  if (!lines?.length) return null;
  return (
    <ul className="space-y-1.5">
      {lines.map((d, i) => {
        const Icon = CHANNEL_ICON[d.channel] || Minus;
        const status = d.status || (d.delivered ? 'SENT' : 'FAILED');
        return (
          <li key={`${d.channel}-${i}`} className="flex items-start gap-2 text-sm">
            {status === 'SENT' && <Check className="mt-0.5 h-4 w-4 shrink-0 text-safe-600" aria-label="Sent" />}
            {status === 'FAILED' && <X className="mt-0.5 h-4 w-4 shrink-0 text-danger-600" aria-label="Failed" />}
            {status === 'SKIPPED' && <Minus className="mt-0.5 h-4 w-4 shrink-0 text-navy-400" aria-label="Skipped" />}
            <div className="min-w-0">
              <p className="flex items-center gap-1.5 font-medium text-navy-900">
                <Icon className="h-3.5 w-3.5 shrink-0 text-navy-400" aria-hidden="true" />
                {CHANNEL_LABEL[d.channel] || d.channel}
              </p>
              <p className="break-words text-xs text-navy-500">{d.detail}</p>
            </div>
          </li>
        );
      })}
    </ul>
  );
}

/** Buttons that open the phone's own WhatsApp, SMS app or dialer with the message filled in. */
export function PhoneActions({ phone, text, countryCode, compact = false }) {
  if (!phone) return null;
  const btn = `inline-flex items-center justify-center gap-1.5 rounded-lg border font-medium transition ${compact ? 'h-8 px-2.5 text-xs' : 'h-9 px-3 text-sm'}`;
  return (
    <div className="flex flex-wrap gap-2">
      <a href={whatsappHref(phone, text, countryCode)} target="_blank" rel="noreferrer"
        className={`${btn} border-safe-500/30 bg-safe-50 text-safe-700 hover:bg-safe-100`}>
        <MessageCircle className="h-4 w-4" aria-hidden="true" /> WhatsApp
      </a>
      <a href={smsHref(phone, text, countryCode)} className={`${btn} border-navy-200 bg-white text-navy-800 hover:bg-navy-50`}>
        <MessageSquare className="h-4 w-4" aria-hidden="true" /> SMS
      </a>
      <a href={telHref(phone, countryCode)} className={`${btn} border-navy-200 bg-white text-navy-800 hover:bg-navy-50`}>
        <Phone className="h-4 w-4" aria-hidden="true" /> Call
      </a>
    </div>
  );
}

/** Groups delivery lines by guardian, keeping guardian order. */
export function groupByGuardian(deliveries) {
  const map = new Map();
  for (const d of deliveries || []) {
    const key = d.guardianId ?? d.guardianName;
    if (!map.has(key)) map.set(key, { id: d.guardianId, name: d.guardianName, phone: d.guardianPhone, lines: [] });
    map.get(key).lines.push(d);
  }
  return [...map.values()];
}
