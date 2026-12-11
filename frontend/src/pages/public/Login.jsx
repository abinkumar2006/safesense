import { useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { Building2, LogIn, UserRound } from 'lucide-react';
import AuthShell from './AuthShell.jsx';
import Button from '../../components/ui/Button.jsx';
import Field from '../../components/ui/Field.jsx';
import { useAuth } from '../../context/AuthContext.jsx';
import { errorMessage, fieldErrors } from '../../api/client.js';

const DEMO = [
  { label: 'Citizen', email: 'citizen@safesense.com', password: 'Citizen@123', icon: UserRound, note: 'Priya — personal safety app' },
  { label: 'Government', email: 'admin@safesense.com', password: 'Admin@123', icon: Building2, note: 'Authority dashboard' },
];

export default function Login() {
  const { login, user } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [form, setForm] = useState({ email: '', password: '' });
  const [errors, setErrors] = useState({});
  const [error, setError] = useState(location.state?.message || '');
  const [loading, setLoading] = useState(false);

  if (user) return <Navigate to={user.role === 'GOVERNMENT' ? '/gov' : '/app'} replace />;

  const validate = () => {
    const e = {};
    if (!form.email.trim()) e.email = 'Email is required';
    else if (!/^\S+@\S+\.\S+$/.test(form.email)) e.email = 'Enter a valid email address';
    if (!form.password) e.password = 'Password is required';
    setErrors(e);
    return Object.keys(e).length === 0;
  };

  const submit = async (e, creds) => {
    e?.preventDefault();
    const c = creds || form;
    if (!creds && !validate()) return;
    setLoading(true);
    setError('');
    try {
      const u = await login(c.email.trim(), c.password);
      const from = location.state?.from;
      const home = u.role === 'GOVERNMENT' ? '/gov' : '/app';
      navigate(from && from.startsWith(home) ? from : home, { replace: true });
    } catch (err) {
      setError(errorMessage(err, 'Could not log in'));
      setErrors(fieldErrors(err));
    } finally {
      setLoading(false);
    }
  };

  return (
    <AuthShell
      title="Welcome back"
      subtitle="Log in to SAFE SENSE"
      footer={
        <p>
          New here?{' '}
          <Link to="/register" className="font-semibold text-teal-700 hover:underline">
            Create an account
          </Link>
        </p>
      }
    >
      <form onSubmit={submit} className="space-y-4" noValidate>
        {error && (
          <div className="rounded-xl border border-danger-500/30 bg-danger-50 px-4 py-3 text-sm text-danger-700" role="alert">
            {error}
          </div>
        )}
        <Field label="Email" type="email" autoComplete="email" value={form.email} error={errors.email}
          onChange={(e) => setForm({ ...form, email: e.target.value })} required />
        <Field label="Password" type="password" autoComplete="current-password" value={form.password} error={errors.password}
          onChange={(e) => setForm({ ...form, password: e.target.value })} required />
        <Button type="submit" size="lg" className="w-full" loading={loading} icon={LogIn}>
          Log in
        </Button>
      </form>

      <div className="mt-8">
        <p className="mb-3 text-xs font-semibold uppercase tracking-wider text-navy-400">Demo accounts</p>
        <div className="grid gap-3 sm:grid-cols-2">
          {DEMO.map((d) => (
            <button
              key={d.email}
              type="button"
              onClick={() => {
                setForm({ email: d.email, password: d.password });
                submit(null, d);
              }}
              disabled={loading}
              className="rounded-2xl border border-navy-100 bg-white p-4 text-left shadow-card transition hover:border-teal-400 hover:shadow-lift disabled:opacity-60"
            >
              <span className="flex items-center gap-2 text-sm font-semibold text-navy-900">
                <d.icon className="h-4 w-4 text-teal-600" aria-hidden="true" /> {d.label}
              </span>
              <span className="mt-1 block text-xs text-navy-500">{d.note}</span>
              <span className="mt-2 block font-mono text-[11px] text-navy-700">{d.email}</span>
              <span className="block font-mono text-[11px] text-navy-700">{d.password}</span>
            </button>
          ))}
        </div>
        <p className="mt-3 text-xs text-navy-500">
          Guardian account to receive SOS alerts: <span className="font-mono">arjun@safesense.com</span> / <span className="font-mono">Citizen@123</span>
        </p>
      </div>
    </AuthShell>
  );
}
