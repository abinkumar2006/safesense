/** Links that open the phone's own SMS, WhatsApp or dialer with a message ready to send. */

const DEFAULT_CC = '91';

/** Digits with country code, as wa.me expects ("919840012345"). */
export function intlDigits(phone, countryCode = DEFAULT_CC) {
  if (!phone) return '';
  const trimmed = String(phone).trim();
  let digits = trimmed.replace(/\D/g, '');
  if (trimmed.startsWith('+')) return digits;
  if (digits.startsWith('00')) return digits.slice(2);
  if (digits.length === 11 && digits.startsWith('0')) digits = digits.slice(1);
  if (digits.length === 10) return `${countryCode}${digits}`;
  return digits;
}

export function telHref(phone, countryCode) {
  const d = intlDigits(phone, countryCode);
  return d ? `tel:+${d}` : '';
}

/** "?&body=" works on both iOS and Android. */
export function smsHref(phone, text, countryCode) {
  const d = intlDigits(phone, countryCode);
  return d ? `sms:+${d}?&body=${encodeURIComponent(text)}` : '';
}

export function whatsappHref(phone, text, countryCode) {
  const d = intlDigits(phone, countryCode);
  return d ? `https://wa.me/${d}?text=${encodeURIComponent(text)}` : '';
}

/** WhatsApp share sheet without a fixed recipient. */
export function whatsappShareHref(text) {
  return `https://wa.me/?text=${encodeURIComponent(text)}`;
}

export function sosText(url, name) {
  return `SOS! ${name ? `This is ${name}. ` : ''}I need help. Follow my live location: ${url}`;
}

export const CHANNEL_LABEL = {
  IN_APP: 'SAFE SENSE app',
  TELEGRAM: 'Telegram',
  EMAIL: 'Email',
  WHATSAPP: 'WhatsApp',
  SMS: 'SMS',
  NONE: 'No channel',
};

export function locationText(lat, lng, name) {
  const maps = `https://www.google.com/maps?q=${Number(lat).toFixed(6)},${Number(lng).toFixed(6)}`;
  return `SOS! ${name ? `This is ${name}. ` : ''}I need help. My location: ${maps}`;
}

const CACHE_KEY = 'ss_guardian_phones';

/** Remembers guardian names and phones on this device, so they can be texted even if the server can't be reached. */
export function cacheGuardians(list) {
  try {
    const slim = (list || []).filter((g) => g.phone).map((g) => ({ id: g.id, name: g.name, phone: g.phone }));
    localStorage.setItem(CACHE_KEY, JSON.stringify(slim));
  } catch {
    /* storage unavailable */
  }
}

export function cachedGuardians() {
  try {
    return JSON.parse(localStorage.getItem(CACHE_KEY) || '[]');
  } catch {
    return [];
  }
}

/** "+919840012345" -> "+91 98400 12345" for display; other formats are shown as typed. */
export function formatPhone(phone) {
  if (!phone) return '';
  const s = String(phone).trim();
  const m = s.match(/^\+91(\d{5})(\d{5})$/);
  return m ? `+91 ${m[1]} ${m[2]}` : s;
}
