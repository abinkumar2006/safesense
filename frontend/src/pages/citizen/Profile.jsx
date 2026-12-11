import { useState } from 'react';
import { KeyRound, LogOut, Mic, MicOff, Save, ShieldCheck, UserRound } from 'lucide-react';
import Card, { CardHeader } from '../../components/ui/Card.jsx';
import Button from '../../components/ui/Button.jsx';
import Badge from '../../components/ui/Badge.jsx';
import Field from '../../components/ui/Field.jsx';
import { useAuth } from '../../context/AuthContext.jsx';
import { useSafety } from '../../context/SafetyContext.jsx';
import { useToast } from '../../context/ToastContext.jsx';
import { authApi } from '../../api/services.js';
import { errorMessage, fieldErrors } from '../../api/client.js';
import { voiceSupported } from '../../hooks/useVoiceGuardian.js';

const VOICE_STATUS = {
  unsupported: { tone: 'neutral', label: 'Not supported in this browser' },
  off: { tone: 'neutral', label: 'Off' },
  starting: { tone: 'info', label: 'Starting…' },
  listening: { tone: 'success', label: 'Listening' },
  denied: { tone: 'danger', label: 'Microphone blocked' },
  error: { tone: 'warning', label: 'Error' },
};

export default function Profile() {
  const { user, setUser, logout } = useAuth();
  const { voice } = useSafety();
  const toast = useToast();
  const [form, setForm] = useState({ fullName: user?.fullName || '', phone: user?.phone || '' });
  const [safeWord, setSafeWord] = useState(user?.safeWord || '');
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState('');

  const saveProfile = async (e) => {
    e.preventDefault();
    if (!form.fullName.trim()) return setErrors({ fullName: 'Name is required' });
    setSaving('profile');
    setErrors({});
    try {
      setUser(await authApi.update({ fullName: form.fullName.trim(), phone: form.phone.trim() }));
      toast.success('Profile saved.');
    } catch (err) {
      setErrors(fieldErrors(err));
      toast.error(errorMessage(err));
    } finally {
      setSaving('');
    }
  };

  const saveWord = async (e) => {
    e.preventDefault();
    const w = safeWord.trim();
    if (w && w.length < 3) return setErrors({ safeWord: 'Use at least 3 characters' });
    if (w && w.split(/\s+/).length > 3) return setErrors({ safeWord: 'Keep it to one to three words' });
    setSaving('word');
    setErrors({});
    try {
      setUser(await authApi.update({ safeWord: w, ...(w ? {} : { voiceGuardianEnabled: false }) }));
      toast.success(w ? 'Safe word saved.' : 'Safe word removed.');
    } catch (err) {
      setErrors(fieldErrors(err));
      toast.error(errorMessage(err));
    } finally {
      setSaving('');
    }
  };

  const toggleVoice = async () => {
    const next = !user.voiceGuardianEnabled;
    if (next && !user.safeWord) {
      setErrors({ safeWord: 'Save a safe word first' });
      return;
    }
    setSaving('voice');
    try {
      setUser(await authApi.update({ voiceGuardianEnabled: next }));
      if (next) voice.start();
      toast.success(next ? 'Voice Guardian is on. Allow the microphone if asked.' : 'Voice Guardian is off.');
    } catch (err) {
      toast.error(errorMessage(err));
    } finally {
      setSaving('');
    }
  };

  const vs = VOICE_STATUS[voice.status] || VOICE_STATUS.off;

  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <div>
        <h1 className="page-title">Profile & settings</h1>
        <p className="muted">{user?.email}</p>
      </div>

      <Card as="form" onSubmit={saveProfile} noValidate>
        <CardHeader title="Your details" icon={UserRound} />
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Full name" value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} error={errors.fullName} required />
          <Field label="Phone" type="tel" value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} error={errors.phone} />
        </div>
        <div className="mt-4 flex justify-end">
          <Button type="submit" icon={Save} loading={saving === 'profile'}>Save</Button>
        </div>
      </Card>

      <Card>
        <CardHeader title="Voice Guardian" subtitle="Say your secret safe word and SOS starts — hands-free." icon={Mic}
          action={<Badge tone={vs.tone}>{vs.label}</Badge>} />
        {!voiceSupported && (
          <p className="mb-4 rounded-xl bg-caution-50 p-3 text-sm text-caution-700">
            This browser doesn't support speech recognition. Voice Guardian works in Chrome, Edge and Safari. The SOS button always works.
          </p>
        )}
        <form onSubmit={saveWord} className="flex flex-col gap-3 sm:flex-row sm:items-start" noValidate>
          <Field className="flex-1" label="Safe word" value={safeWord} onChange={(e) => setSafeWord(e.target.value)} error={errors.safeWord}
            hint="Pick an unusual word you wouldn't say by accident, e.g. 'pineapple'." autoComplete="off" />
          <Button type="submit" variant="secondary" icon={KeyRound} loading={saving === 'word'} className="sm:mt-7">Save word</Button>
        </form>

        <div className="mt-5 flex flex-col gap-3 rounded-2xl bg-navy-50 p-4 sm:flex-row sm:items-center sm:justify-between">
          <div className="text-sm text-navy-700">
            <p className="font-semibold text-navy-900">{user?.voiceGuardianEnabled ? 'Voice Guardian is on' : 'Voice Guardian is off'}</p>
            <p>When on, the microphone listens for your safe word while SAFE SENSE is open. Audio never leaves your browser.</p>
            {voice.status === 'listening' && voice.lastHeard && <p className="mt-1 text-xs text-navy-500">Last heard: "{voice.lastHeard}"</p>}
            {voice.errorText && <p className="mt-1 text-xs font-medium text-danger-600">{voice.errorText}</p>}
          </div>
          <Button variant={user?.voiceGuardianEnabled ? 'secondary' : 'primary'} icon={user?.voiceGuardianEnabled ? MicOff : Mic}
            onClick={toggleVoice} loading={saving === 'voice'} disabled={!voiceSupported && !user?.voiceGuardianEnabled}>
            {user?.voiceGuardianEnabled ? 'Turn off' : 'Turn on'}
          </Button>
        </div>
      </Card>

      <Card>
        <CardHeader title="Privacy" icon={ShieldCheck} />
        <ul className="space-y-2 text-sm text-navy-600">
          <li>• Your location is only shared while an SOS, journey or live share is active.</li>
          <li>• Tracking links expire automatically.</li>
          <li>• Other citizens only see your first name on reports.</li>
        </ul>
      </Card>

      <Button variant="secondary" icon={LogOut} onClick={() => logout()} className="w-full sm:w-auto">Log out</Button>
    </div>
  );
}
