import { useCallback, useEffect, useState } from 'react';
import {
  BellRing, Check, Copy, Info, Mail, MessageCircle, MessageSquare, Phone, Radio, RefreshCw, Send, Share2, Smartphone,
  Trash2, TriangleAlert, UserPlus, Users,
} from 'lucide-react';
import Card, { CardHeader } from '../../components/ui/Card.jsx';
import Button from '../../components/ui/Button.jsx';
import Badge from '../../components/ui/Badge.jsx';
import Field from '../../components/ui/Field.jsx';
import Modal from '../../components/ui/Modal.jsx';
import { EmptyState, ErrorBanner, SkeletonCard } from '../../components/ui/Feedback.jsx';
import { ShareLinkBox, ShareLiveModal } from '../../components/ShareLive.jsx';
import { DeliveryLines } from '../../components/AlertDelivery.jsx';
import { guardianApi } from '../../api/services.js';
import { errorMessage, fieldErrors } from '../../api/client.js';
import { useToast } from '../../context/ToastContext.jsx';
import { useSafety } from '../../context/SafetyContext.jsx';
import { useInterval } from '../../hooks/useDebounce.js';
import { initials } from '../../utils/format.js';
import { cacheGuardians, formatPhone, smsHref, telHref, whatsappHref, whatsappShareHref } from '../../utils/contact.js';

const RELATIONSHIPS = ['Parent', 'Mother', 'Father', 'Sibling', 'Spouse', 'Partner', 'Friend', 'Colleague', 'Neighbour', 'Other'];
const EMPTY = { name: '', phone: '', email: '', relationship: 'Friend' };
const CHANNEL_ICON = { IN_APP: Smartphone, TELEGRAM: Send, EMAIL: Mail, WHATSAPP: MessageCircle, SMS: MessageSquare };
const CHANNEL_NAME = { IN_APP: 'SAFE SENSE app', TELEGRAM: 'Telegram', EMAIL: 'Email', WHATSAPP: 'WhatsApp', SMS: 'SMS' };

export default function Guardians() {
  const toast = useToast();
  const { share } = useSafety();
  const [list, setList] = useState(null);
  const [setup, setSetup] = useState(null);
  const [error, setError] = useState('');
  const [adding, setAdding] = useState(false);
  const [form, setForm] = useState(EMPTY);
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);
  const [removing, setRemoving] = useState(null);
  const [shareOpen, setShareOpen] = useState(false);
  const [inviteFor, setInviteFor] = useState(null);
  const [tests, setTests] = useState({});

  const load = useCallback(async () => {
    setError('');
    try {
      const [g, c] = await Promise.all([guardianApi.list(), guardianApi.channels().catch(() => null)]);
      setList(g);
      cacheGuardians(g);
      if (c) setSetup(c);
    } catch (e) {
      setError(errorMessage(e, 'Could not load your Guardian Circle'));
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  // while an invite is open, watch for the guardian pressing Start in Telegram
  useInterval(() => {
    guardianApi.list().then(setList).catch(() => {});
  }, inviteFor ? 5000 : null);

  const outside = !setup?.demoAccount;
  const ready = (code) => Boolean(setup?.channels?.find((c) => c.channel === code)?.ready) && (code === 'IN_APP' || outside);
  const telegramReady = ready('TELEGRAM');
  const cc = setup?.defaultCountryCode || '91';

  const save = async (e) => {
    e.preventDefault();
    const errs = {};
    if (!form.name.trim()) errs.name = 'Name is required';
    if (!form.phone.trim() && !form.email.trim()) errs.phone = 'Add a phone number or an email';
    if (form.phone && !/^[+0-9 ()-]{6,30}$/.test(form.phone)) errs.phone = 'Enter a valid phone number';
    if (form.email && !/^\S+@\S+\.\S+$/.test(form.email)) errs.email = 'Enter a valid email address';
    setErrors(errs);
    if (Object.keys(errs).length) return;
    setSaving(true);
    try {
      const g = await guardianApi.add({ ...form, phone: form.phone.trim() || null, email: form.email.trim() || null });
      setList((l) => [...(l || []), g]);
      setAdding(false);
      setForm(EMPTY);
      toast.success(g.registeredUser ? `${g.name} is on SAFE SENSE and gets instant in-app alerts.` : `${g.name} added to your Guardian Circle.`);
      if (telegramReady) setInviteFor(g);
    } catch (err) {
      setErrors(fieldErrors(err));
      toast.error(errorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const remove = async () => {
    const g = removing;
    try {
      await guardianApi.remove(g.id);
      setList((l) => l.filter((x) => x.id !== g.id));
      toast.info(`${g.name} removed.`);
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setRemoving(null);
    }
  };

  const sendTest = async (g) => {
    setTests((t) => ({ ...t, [g.id]: { loading: true } }));
    try {
      const results = await guardianApi.test(g.id);
      setTests((t) => ({ ...t, [g.id]: { results } }));
      const sent = results.filter((r) => r.delivered).length;
      if (sent) toast.success(`Test alert sent to ${g.name} on ${sent} channel${sent === 1 ? '' : 's'}.`);
      else toast.info(`Nothing could reach ${g.name} automatically yet. See the details on their card.`);
    } catch (e) {
      setTests((t) => ({ ...t, [g.id]: { error: errorMessage(e) } }));
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="page-title">Guardian Circle</h1>
          <p className="muted">The people alerted when you raise an SOS or start a protected journey.</p>
        </div>
        <Button icon={UserPlus} onClick={() => setAdding(true)}>Add guardian</Button>
      </div>

      <ErrorBanner message={error} onRetry={load} />

      {setup?.demoAccount && (
        <div className="flex gap-3 rounded-2xl border border-caution-500/30 bg-caution-50 p-4 text-sm text-caution-700" role="note">
          <TriangleAlert className="mt-0.5 h-5 w-5 shrink-0" aria-hidden="true" />
          <p>
            <span className="font-semibold">This is the shared demo account.</span> Anyone can sign in to it, so alerts stay inside the app:
            no real emails or Telegram messages are sent. Create your own account to alert your real guardians.
          </p>
        </div>
      )}

      <div className="grid gap-5 lg:grid-cols-[1.4fr_1fr]">
        <div className="space-y-3">
          {!list && <SkeletonCard lines={3} />}
          {list && list.length === 0 && (
            <EmptyState icon={Users} title="No guardians yet" message="Add family or friends you trust. They'll be alerted the moment you need help."
              action={<Button icon={UserPlus} onClick={() => setAdding(true)}>Add your first guardian</Button>} />
          )}
          {list?.map((g) => {
            const test = tests[g.id];
            const chips = [];
            if (g.registeredUser) chips.push(<Badge key="app" tone="success" icon={BellRing}>SAFE SENSE app</Badge>);
            if (g.telegramConnected && outside) chips.push(<Badge key="tg" tone="success" icon={Send}>Telegram</Badge>);
            if (g.email && ready('EMAIL')) chips.push(<Badge key="em" tone="success" icon={Mail}>Email</Badge>);
            if (g.phone && ready('WHATSAPP')) chips.push(<Badge key="wa" tone="success" icon={MessageCircle}>WhatsApp</Badge>);
            if (g.phone && ready('SMS')) chips.push(<Badge key="sms" tone="success" icon={MessageSquare}>SMS</Badge>);
            const automatic = chips.length > 0;
            return (
              <Card key={g.id} className="space-y-3">
                <div className="flex items-start gap-4">
                  <span className="flex h-12 w-12 shrink-0 items-center justify-center rounded-full bg-navy-900 text-sm font-semibold text-white">{initials(g.name)}</span>
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <p className="font-semibold text-navy-900">{g.name}</p>
                      {g.relationship && <span className="text-xs text-navy-500">{g.relationship}</span>}
                    </div>
                    <div className="mt-1 flex flex-wrap gap-x-4 gap-y-1 text-sm text-navy-600">
                      {g.phone && (
                        <a href={telHref(g.phone, cc)} className="inline-flex items-center gap-1 hover:text-teal-700">
                          <Phone className="h-3.5 w-3.5" aria-hidden="true" /> {formatPhone(g.phone)}
                        </a>
                      )}
                      {g.email && (
                        <a href={`mailto:${g.email}`} className="inline-flex min-w-0 items-center gap-1 truncate hover:text-teal-700">
                          <Mail className="h-3.5 w-3.5 shrink-0" aria-hidden="true" /> {g.email}
                        </a>
                      )}
                    </div>
                    <div className="mt-2 flex flex-wrap items-center gap-1.5">
                      {chips}
                      {!automatic && <Badge tone="warning">No automatic alerts yet</Badge>}
                    </div>
                  </div>
                  <Button variant="ghost" size="icon" onClick={() => setRemoving(g)} aria-label={`Remove ${g.name}`}>
                    <Trash2 className="h-4 w-4 text-navy-400" />
                  </Button>
                </div>

                <div className="flex flex-wrap gap-2">
                  {telegramReady && !g.telegramConnected && (
                    <Button size="sm" variant="subtle" icon={Send} onClick={() => setInviteFor(g)}>Connect Telegram</Button>
                  )}
                  <Button size="sm" variant="secondary" icon={BellRing} loading={test?.loading} onClick={() => sendTest(g)}>
                    Send test alert
                  </Button>
                </div>

                {test?.error && <p className="text-sm text-danger-700">{test.error}</p>}
                {test?.results && (
                  <div className="rounded-xl border border-navy-100 bg-navy-50/50 p-3">
                    <p className="mb-2 text-xs font-semibold uppercase tracking-wide text-navy-500">Test alert result</p>
                    <DeliveryLines lines={test.results} />
                  </div>
                )}
              </Card>
            );
          })}
        </div>

        <div className="space-y-4">
          <Card>
            <CardHeader title="How alerts reach them" subtitle="Every channel that can reach a guardian is used at once." icon={BellRing} />
            {!setup && <SkeletonCard lines={3} />}
            {setup && (
              <ul className="space-y-3">
                {setup.channels.map((c) => {
                  const Icon = CHANNEL_ICON[c.channel] || BellRing;
                  return (
                    <li key={c.channel} className="flex items-start gap-3">
                      <span className={`mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-lg ${c.ready ? 'bg-safe-50 text-safe-700' : 'bg-navy-50 text-navy-400'}`}>
                        <Icon className="h-4 w-4" aria-hidden="true" />
                      </span>
                      <div className="min-w-0 text-sm">
                        <p className="font-medium text-navy-900">
                          {CHANNEL_NAME[c.channel] || c.channel}{' '}
                          <span className={c.ready ? 'text-safe-700' : 'text-navy-400'}>{c.ready ? '· On' : '· Off'}</span>
                        </p>
                        <p className="break-words text-xs text-navy-500">{c.detail}</p>
                      </div>
                    </li>
                  );
                })}
                <li className="flex items-start gap-3">
                  <span className="mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-safe-50 text-safe-700">
                    <Phone className="h-4 w-4" aria-hidden="true" />
                  </span>
                  <div className="min-w-0 text-sm">
                    <p className="font-medium text-navy-900">From your phone <span className="text-safe-700">· Always</span></p>
                    <p className="text-xs text-navy-500">The SOS screen has one-tap WhatsApp, SMS and Call buttons for every guardian with a phone number.</p>
                  </div>
                </li>
              </ul>
            )}
          </Card>

          <Card>
            <CardHeader title="Live location sharing" subtitle="Send a link that shows where you are, live." icon={Radio} />
            {share?.id ? (
              <div className="space-y-3">
                <ShareLinkBox url={share.url} />
                <Button variant="secondary" className="w-full" onClick={() => setShareOpen(true)}>Manage sharing</Button>
              </div>
            ) : (
              <Button className="w-full" icon={Radio} onClick={() => setShareOpen(true)}>Start sharing</Button>
            )}
          </Card>

          <Card className="bg-navy-50/60">
            <div className="flex gap-3 text-sm text-navy-700">
              <Info className="mt-0.5 h-5 w-5 shrink-0 text-teal-600" aria-hidden="true" />
              <div className="space-y-2">
                <p>Guardians with a SAFE SENSE account (same email) get alerts in the app. Everyone else can connect Telegram in a tap, free.</p>
                <p>Use <span className="font-medium">Send test alert</span> to check what actually reaches each person. SAFE SENSE shows exactly what was sent and never pretends a message went out.</p>
              </div>
            </div>
          </Card>
        </div>
      </div>

      <Modal open={adding} onClose={() => setAdding(false)} title="Add a guardian" description="Add their phone with country code, and their email if you have it."
        footer={<><Button variant="secondary" onClick={() => setAdding(false)}>Cancel</Button><Button type="submit" form="guardian-form" loading={saving}>Add guardian</Button></>}>
        <form id="guardian-form" onSubmit={save} className="space-y-4" noValidate>
          <Field label="Name" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} error={errors.name} required autoComplete="name" />
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Phone" type="tel" value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} error={errors.phone} placeholder="+91 98400 12345" />
            <Field label="Email" type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} error={errors.email} placeholder="name@example.com" />
          </div>
          <Field as="select" label="Relationship" value={form.relationship} onChange={(e) => setForm({ ...form, relationship: e.target.value })}>
            {RELATIONSHIPS.map((r) => <option key={r} value={r}>{r}</option>)}
          </Field>
        </form>
      </Modal>

      <Modal open={Boolean(removing)} onClose={() => setRemoving(null)} title={`Remove ${removing?.name}?`} description="They will no longer be alerted when you raise an SOS." size="sm"
        footer={<><Button variant="secondary" onClick={() => setRemoving(null)}>Keep</Button><Button variant="danger" onClick={remove}>Remove</Button></>}>
        <span />
      </Modal>

      <TelegramInviteModal guardian={inviteFor} connected={Boolean(list?.find((x) => x.id === inviteFor?.id)?.telegramConnected)}
        countryCode={cc} onClose={() => setInviteFor(null)} />

      <ShareLiveModal open={shareOpen} onClose={() => setShareOpen(false)} />
    </div>
  );
}

/** Shows a guardian's personal Telegram invite and ways to send it to them. */
function TelegramInviteModal({ guardian, connected, countryCode, onClose }) {
  const [invite, setInvite] = useState(null);
  const [error, setError] = useState('');
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    setInvite(null);
    setError('');
    if (!guardian) return;
    guardianApi.telegramInvite(guardian.id).then(setInvite).catch((e) => setError(errorMessage(e)));
  }, [guardian]);

  if (!guardian) return null;

  const copy = async () => {
    try {
      await navigator.clipboard.writeText(invite.shareText);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      /* clipboard blocked */
    }
  };
  const shareNative = async () => {
    if (navigator.share) {
      try {
        await navigator.share({ title: 'SAFE SENSE guardian invite', text: invite.shareText });
      } catch {
        /* cancelled */
      }
    } else copy();
  };

  return (
    <Modal open onClose={onClose} title={`Connect ${guardian.name} on Telegram`}
      description="Free and instant: they get your SOS alerts and live location as Telegram messages."
      footer={<Button variant="secondary" onClick={onClose}>{connected ? 'Done' : 'Close'}</Button>}>
      {error && <p className="text-sm text-danger-700">{error}</p>}
      {!invite && !error && <SkeletonCard lines={2} />}
      {invite && connected && (
        <div className="flex items-center gap-3 rounded-2xl bg-safe-50 p-4 text-safe-700">
          <Check className="h-6 w-6 shrink-0" aria-hidden="true" />
          <p className="text-sm font-medium">{guardian.name} is connected. They'll get your alerts on Telegram.</p>
        </div>
      )}
      {invite && !connected && (
        <div className="space-y-4">
          <ol className="list-decimal space-y-1 pl-5 text-sm text-navy-700">
            <li>Send {guardian.name} the invite below.</li>
            <li>They open the link and press <span className="font-semibold">Start</span> in Telegram.</li>
            <li>This page turns green when they're connected.</li>
          </ol>
          <div className="flex flex-wrap gap-2">
            <a href={guardian.phone ? whatsappHref(guardian.phone, invite.shareText, countryCode) : whatsappShareHref(invite.shareText)}
              target="_blank" rel="noreferrer"
              className="inline-flex h-10 items-center gap-2 rounded-xl bg-safe-600 px-4 text-sm font-semibold text-white hover:bg-safe-700">
              <MessageCircle className="h-4 w-4" aria-hidden="true" /> Send on WhatsApp
            </a>
            {guardian.phone && (
              <a href={smsHref(guardian.phone, invite.shareText, countryCode)}
                className="inline-flex h-10 items-center gap-2 rounded-xl border border-navy-200 bg-white px-4 text-sm font-medium text-navy-800 hover:bg-navy-50">
                <MessageSquare className="h-4 w-4" aria-hidden="true" /> SMS
              </a>
            )}
            <Button variant="secondary" icon={copied ? Check : Copy} onClick={copy}>{copied ? 'Copied' : 'Copy'}</Button>
            <Button variant="ghost" icon={Share2} onClick={shareNative}>Share</Button>
          </div>
          <div>
            <p className="label">Invite link</p>
            <input readOnly value={invite.url} className="input font-mono text-xs" aria-label="Telegram invite link" onFocus={(e) => e.target.select()} />
          </div>
          <p className="flex items-center gap-2 text-xs text-navy-500">
            <RefreshCw className="h-3.5 w-3.5 animate-spin" aria-hidden="true" /> Waiting for {guardian.name} to press Start…
          </p>
        </div>
      )}
    </Modal>
  );
}
