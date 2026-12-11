import { useCallback, useEffect, useState } from 'react';
import { BellRing, Info, Mail, Phone, Radio, Trash2, UserPlus, Users } from 'lucide-react';
import Card, { CardHeader } from '../../components/ui/Card.jsx';
import Button from '../../components/ui/Button.jsx';
import Badge from '../../components/ui/Badge.jsx';
import Field from '../../components/ui/Field.jsx';
import Modal from '../../components/ui/Modal.jsx';
import { EmptyState, ErrorBanner, SkeletonCard } from '../../components/ui/Feedback.jsx';
import { ShareLinkBox, ShareLiveModal } from '../../components/ShareLive.jsx';
import { guardianApi } from '../../api/services.js';
import { errorMessage, fieldErrors } from '../../api/client.js';
import { useToast } from '../../context/ToastContext.jsx';
import { useSafety } from '../../context/SafetyContext.jsx';
import { initials } from '../../utils/format.js';

const RELATIONSHIPS = ['Parent', 'Mother', 'Father', 'Sibling', 'Spouse', 'Partner', 'Friend', 'Colleague', 'Neighbour', 'Other'];
const EMPTY = { name: '', phone: '', email: '', relationship: 'Friend' };

export default function Guardians() {
  const toast = useToast();
  const { share } = useSafety();
  const [list, setList] = useState(null);
  const [error, setError] = useState('');
  const [adding, setAdding] = useState(false);
  const [form, setForm] = useState(EMPTY);
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);
  const [removing, setRemoving] = useState(null);
  const [shareOpen, setShareOpen] = useState(false);

  const load = useCallback(async () => {
    setError('');
    try {
      setList(await guardianApi.list());
    } catch (e) {
      setError(errorMessage(e, 'Could not load your Guardian Circle'));
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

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
      toast.success(g.registeredUser ? `${g.name} is on SAFE SENSE and will get instant in-app alerts.` : `${g.name} added to your Guardian Circle.`);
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

      <div className="grid gap-5 lg:grid-cols-[1.4fr_1fr]">
        <div className="space-y-3">
          {!list && <SkeletonCard lines={3} />}
          {list && list.length === 0 && (
            <EmptyState icon={Users} title="No guardians yet" message="Add family or friends you trust. They'll be alerted the moment you need help."
              action={<Button icon={UserPlus} onClick={() => setAdding(true)}>Add your first guardian</Button>} />
          )}
          {list?.map((g) => (
            <Card key={g.id} className="flex items-center gap-4">
              <span className="flex h-12 w-12 shrink-0 items-center justify-center rounded-full bg-navy-900 text-sm font-semibold text-white">{initials(g.name)}</span>
              <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-center gap-2">
                  <p className="font-semibold text-navy-900">{g.name}</p>
                  {g.relationship && <span className="text-xs text-navy-500">{g.relationship}</span>}
                  {g.registeredUser ? <Badge tone="success" icon={BellRing}>Instant in-app alerts</Badge> : <Badge tone="neutral">Share link manually</Badge>}
                </div>
                <div className="mt-1 flex flex-wrap gap-x-4 gap-y-1 text-sm text-navy-600">
                  {g.phone && (
                    <a href={`tel:${g.phone.replace(/\s/g, '')}`} className="inline-flex items-center gap-1 hover:text-teal-700">
                      <Phone className="h-3.5 w-3.5" aria-hidden="true" /> {g.phone}
                    </a>
                  )}
                  {g.email && (
                    <a href={`mailto:${g.email}`} className="inline-flex min-w-0 items-center gap-1 truncate hover:text-teal-700">
                      <Mail className="h-3.5 w-3.5 shrink-0" aria-hidden="true" /> {g.email}
                    </a>
                  )}
                </div>
              </div>
              <Button variant="ghost" size="icon" onClick={() => setRemoving(g)} aria-label={`Remove ${g.name}`}>
                <Trash2 className="h-4 w-4 text-navy-400" />
              </Button>
            </Card>
          ))}
        </div>

        <div className="space-y-4">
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
                <p>Guardians who have a SAFE SENSE account (matched by email) receive SOS alerts instantly in their notification feed.</p>
                <p>For everyone else, share your tracking link directly. SMS and WhatsApp delivery are a planned extension — SAFE SENSE never pretends a text was sent.</p>
              </div>
            </div>
          </Card>
        </div>
      </div>

      <Modal open={adding} onClose={() => setAdding(false)} title="Add a guardian" description="Use their email if they have SAFE SENSE, so alerts reach them in-app."
        footer={<><Button variant="secondary" onClick={() => setAdding(false)}>Cancel</Button><Button type="submit" form="guardian-form" loading={saving}>Add guardian</Button></>}>
        <form id="guardian-form" onSubmit={save} className="space-y-4" noValidate>
          <Field label="Name" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} error={errors.name} required autoComplete="name" />
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Phone" type="tel" value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} error={errors.phone} placeholder="+91 …" />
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

      <ShareLiveModal open={shareOpen} onClose={() => setShareOpen(false)} />
    </div>
  );
}
