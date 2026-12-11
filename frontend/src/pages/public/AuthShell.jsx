import { Link } from 'react-router-dom';
import { Eye, Lightbulb, ShieldCheck, TrendingUp } from 'lucide-react';
import Logo from '../../components/ui/Logo.jsx';

/** Two-column layout shared by the login and register pages. */
export default function AuthShell({ title, subtitle, children, footer }) {
  return (
    <div className="grid min-h-screen lg:grid-cols-2">
      <div className="relative hidden overflow-hidden bg-navy-950 p-10 text-white lg:flex lg:flex-col">
        <div className="absolute -right-24 -top-24 h-96 w-96 rounded-full bg-teal-500/20 blur-3xl" aria-hidden="true" />
        <div className="absolute -bottom-32 -left-16 h-96 w-96 rounded-full bg-navy-500/30 blur-3xl" aria-hidden="true" />
        <Link to="/welcome" className="relative">
          <Logo light />
        </Link>
        <div className="relative mt-auto max-w-md">
          <p className="text-sm font-semibold uppercase tracking-widest text-teal-300">Predict. Prevent. Protect. Improve.</p>
          <h2 className="mt-3 text-3xl font-bold leading-tight">Know how safe a place is — and help make it safer.</h2>
          <ul className="mt-8 space-y-4 text-sm text-navy-100">
            <li className="flex gap-3"><Eye className="h-5 w-5 shrink-0 text-teal-300" aria-hidden="true" /> A live 0–100 safety score for any place and hour, with the reasons behind it.</li>
            <li className="flex gap-3"><ShieldCheck className="h-5 w-5 shrink-0 text-teal-300" aria-hidden="true" /> SOS, Guardian Circle, live tracking and Sleep Protection for every journey.</li>
            <li className="flex gap-3"><Lightbulb className="h-5 w-5 shrink-0 text-teal-300" aria-hidden="true" /> Report faulty lights and unsafe spots; follow them until they are fixed.</li>
            <li className="flex gap-3"><TrendingUp className="h-5 w-5 shrink-0 text-teal-300" aria-hidden="true" /> Authorities see what to fix first — and whether the fix actually worked.</li>
          </ul>
        </div>
      </div>
      <div className="flex flex-col justify-center px-5 py-10 sm:px-10">
        <div className="mx-auto w-full max-w-md">
          <Link to="/welcome" className="mb-8 inline-block lg:hidden">
            <Logo />
          </Link>
          <h1 className="text-2xl font-bold text-navy-900">{title}</h1>
          {subtitle && <p className="mt-1 text-sm text-navy-500">{subtitle}</p>}
          <div className="mt-6">{children}</div>
          {footer && <div className="mt-6 text-sm text-navy-600">{footer}</div>}
        </div>
      </div>
    </div>
  );
}
