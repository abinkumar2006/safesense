import { Link } from 'react-router-dom';
import {
  Activity,
  ArrowRight,
  BadgeCheck,
  Baby,
  Bell,
  Building2,
  CheckCircle2,
  ClipboardCheck,
  Database,
  Eye,
  GraduationCap,
  HeartHandshake,
  Landmark,
  Lightbulb,
  Map,
  MapPin,
  Mic,
  Moon,
  Navigation,
  Radio,
  Search,
  Server,
  ShieldCheck,
  Siren,
  TrendingUp,
  UserRound,
  Users,
  Wrench,
} from 'lucide-react';
import Logo from '../../components/ui/Logo.jsx';
import ScoreGauge from '../../components/ui/ScoreGauge.jsx';
import { useAuth } from '../../context/AuthContext.jsx';

const PILLARS = [
  {
    icon: ShieldCheck,
    title: 'Personal Safety',
    text: 'One-tap SOS with a cancel window, Guardian Circle alerts, live location links, Voice Guardian safe word and Sleep Protection for night travel.',
    points: ['SOS + live tracking', 'Voice safe word', 'Sleep Protection Mode'],
  },
  {
    icon: Eye,
    title: 'Environmental Intelligence',
    text: 'A Dynamic Safety Score for any place and hour, built from lighting, crowd activity, incidents, infrastructure and emergency access — with the reasons shown.',
    points: ['0–100 safety score', 'AI Safe Route', 'Risk by hour of day'],
  },
  {
    icon: Users,
    title: 'Community',
    text: 'Citizens report faulty lights and unsafe spots, upvote what matters and track every report until it is fixed — while authorities act on a prioritised queue.',
    points: ['Report → Resolve', '"Me too" upvotes', 'Government dashboard'],
  },
];

const EXAMPLES = [
  {
    score: 87,
    place: 'Busy market street, 7 PM',
    factors: ['Good lighting', 'Active area', 'Police station 400 m away'],
    verdict: 'Good lighting + active area + emergency help nearby → relatively safe',
  },
  {
    score: 56,
    place: 'Residential lane, 10 PM',
    factors: ['2 of 5 lights faulty', 'Moderate activity', 'Few past incidents'],
    verdict: 'Poor lighting + late-night hours → elevated risk',
  },
  {
    score: 31,
    place: 'Warehouse road, 11 PM',
    factors: ['No working lights', 'Isolated at night', '12 incidents within 400 m'],
    verdict: 'Poor lighting + low activity + higher historical incident density → high risk',
  },
];

const AUDIENCES = [
  { icon: UserRound, label: 'Women' },
  { icon: Baby, label: 'Children' },
  { icon: HeartHandshake, label: 'Elderly' },
  { icon: GraduationCap, label: 'Students' },
  { icon: Users, label: 'Public' },
  { icon: Building2, label: 'Institutions' },
  { icon: BadgeCheck, label: 'Organizations' },
  { icon: Landmark, label: 'Government' },
];

const FLOW = [
  { icon: MapPin, title: 'Report', text: 'A citizen pins a faulty light, damaged road or unsafe spot, with a photo.' },
  { icon: ClipboardCheck, title: 'Verify', text: 'Duplicates are clustered; authorities verify and the engine ranks priority.' },
  { icon: Activity, title: 'Track', text: 'Assigned to a team, every step is time-stamped and visible to the reporter.' },
  { icon: Wrench, title: 'Resolve', text: 'The fix is applied and the safety score is re-measured: before → after.' },
];

const TECH = [
  { icon: Map, name: 'React 18 + Vite', text: 'Tailwind CSS, React Router, Leaflet + OpenStreetMap, Recharts' },
  { icon: Server, name: 'Spring Boot 3', text: 'REST APIs, Spring Security + JWT, Bean Validation, Swagger' },
  { icon: Activity, name: 'Safety Intelligence Engine', text: 'Transparent weighted-rule model with explanations' },
  { icon: Database, name: 'PostgreSQL 16', text: 'Hibernate / JPA, bounding-box + Haversine proximity' },
  { icon: Navigation, name: 'OSRM routing', text: 'Route alternatives scored segment by segment' },
  { icon: Bell, name: 'Guardian alerts', text: 'In-app, Telegram bot, email (Brevo), SMS & WhatsApp (Twilio)' },
];

export default function Landing() {
  const { user } = useAuth();
  const appHome = user ? (user.role === 'GOVERNMENT' ? '/gov' : '/app') : null;

  return (
    <div className="bg-white text-navy-900">
      {/* nav */}
      <header className="sticky top-0 z-50 border-b border-navy-100/70 bg-white/85 backdrop-blur">
        <div className="mx-auto flex h-16 max-w-6xl items-center justify-between px-5">
          <Logo />
          <nav className="hidden items-center gap-7 text-sm font-medium text-navy-600 md:flex" aria-label="Sections">
            <a href="#pillars" className="hover:text-navy-900">Features</a>
            <a href="#score" className="hover:text-navy-900">Safety score</a>
            <a href="#flow" className="hover:text-navy-900">How it works</a>
            <a href="#tech" className="hover:text-navy-900">Technology</a>
          </nav>
          <div className="flex items-center gap-2">
            {appHome ? (
              <Link to={appHome} className="rounded-xl bg-teal-600 px-4 py-2 text-sm font-semibold text-white hover:bg-teal-700">
                Open app
              </Link>
            ) : (
              <>
                <Link to="/login" className="rounded-xl px-3 py-2 text-sm font-semibold text-navy-700 hover:bg-navy-50">
                  Log in
                </Link>
                <Link to="/register" className="rounded-xl bg-teal-600 px-4 py-2 text-sm font-semibold text-white hover:bg-teal-700">
                  Get started
                </Link>
              </>
            )}
          </div>
        </div>
      </header>

      {/* hero */}
      <section className="relative overflow-hidden bg-navy-950 text-white">
        <div className="absolute -right-32 -top-40 h-[28rem] w-[28rem] rounded-full bg-teal-500/25 blur-3xl" aria-hidden="true" />
        <div className="absolute -bottom-40 left-0 h-[26rem] w-[26rem] rounded-full bg-navy-500/30 blur-3xl" aria-hidden="true" />
        <div className="relative mx-auto grid max-w-6xl items-center gap-12 px-5 py-16 sm:py-24 lg:grid-cols-[1.1fr_0.9fr]">
          <div>
            <p className="inline-flex items-center gap-2 rounded-full border border-teal-400/30 bg-teal-400/10 px-3 py-1 text-xs font-semibold uppercase tracking-widest text-teal-200">
              <ShieldCheck className="h-3.5 w-3.5" aria-hidden="true" /> AI-powered community safety
            </p>
            <h1 className="mt-5 text-4xl font-bold leading-[1.1] sm:text-5xl lg:text-6xl">
              Predict. Prevent.
              <br />
              <span className="text-teal-300">Protect. Improve.</span>
            </h1>
            <p className="mt-6 max-w-xl text-lg text-navy-100">
              SAFE SENSE tells you how safe a place is before and during your journey, explains why, and connects citizens with
              authorities to fix what makes streets unsafe — then measures whether the fix worked.
            </p>
            <div className="mt-8 flex flex-wrap gap-3">
              <Link to={appHome || '/register'} className="inline-flex items-center gap-2 rounded-xl bg-teal-500 px-5 py-3 font-semibold text-navy-950 hover:bg-teal-400">
                {appHome ? 'Open the app' : 'Get started free'} <ArrowRight className="h-4 w-4" aria-hidden="true" />
              </Link>
              {!appHome && (
                <Link to="/login" className="inline-flex items-center gap-2 rounded-xl border border-white/20 px-5 py-3 font-semibold text-white hover:bg-white/10">
                  Try the demo
                </Link>
              )}
            </div>
            <p className="mt-6 text-xs font-semibold uppercase tracking-[0.2em] text-navy-300">
              For citizens. For cities. For every journey in between.
            </p>
          </div>

          {/* phone mock */}
          <div className="mx-auto w-full max-w-[320px]">
            <div className="rounded-[2.5rem] border border-white/10 bg-white/5 p-3 shadow-2xl">
              <div className="overflow-hidden rounded-[2rem] bg-surface text-navy-900">
                <div className="flex items-center justify-between bg-white px-4 py-3">
                  <Logo />
                  <Bell className="h-4 w-4 text-navy-500" aria-hidden="true" />
                </div>
                <div className="space-y-3 p-4">
                  <div className="rounded-2xl bg-white p-4 text-center shadow-card">
                    <p className="text-xs font-medium text-navy-500">Your location · 9:40 PM</p>
                    <ScoreGauge score={74} size={150} />
                    <p className="mt-2 text-xs text-navy-500">Good lighting + active area + police nearby</p>
                  </div>
                  <div className="grid grid-cols-3 gap-2 text-center text-[10px] font-medium">
                    {[
                      { i: Navigation, l: 'Safe route' },
                      { i: Radio, l: 'Share live' },
                      { i: Moon, l: 'Sleep mode' },
                    ].map((a) => (
                      <div key={a.l} className="rounded-xl bg-white p-2 shadow-card">
                        <a.i className="mx-auto mb-1 h-4 w-4 text-teal-600" aria-hidden="true" />
                        {a.l}
                      </div>
                    ))}
                  </div>
                  <div className="flex items-center justify-between rounded-2xl bg-white p-3 shadow-card">
                    <span className="text-xs font-medium">Guardian Circle · 3</span>
                    <span className="flex h-12 w-12 items-center justify-center rounded-full bg-danger-600 text-sm font-extrabold text-white shadow-sos">SOS</span>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* problem / vision */}
      <section className="mx-auto grid max-w-6xl gap-6 px-5 py-20 md:grid-cols-2">
        <div className="rounded-3xl border border-navy-100 bg-surface p-8">
          <p className="text-xs font-semibold uppercase tracking-widest text-danger-600">The problem</p>
          <h2 className="mt-3 text-2xl font-bold">Apps optimise for distance. Nobody optimises for safety.</h2>
          <ul className="mt-5 space-y-3 text-navy-600">
            <li className="flex gap-3"><Search className="mt-0.5 h-5 w-5 shrink-0 text-navy-400" aria-hidden="true" /> Navigation apps pick the shortest path; emergency apps only react after something happens.</li>
            <li className="flex gap-3"><MapPin className="mt-0.5 h-5 w-5 shrink-0 text-navy-400" aria-hidden="true" /> People lack reliable safety information about a place before or during a journey.</li>
            <li className="flex gap-3"><Lightbulb className="mt-0.5 h-5 w-5 shrink-0 text-navy-400" aria-hidden="true" /> Cities struggle to collect and prioritise faulty lights, unsafe roads, isolated areas and hotspots.</li>
          </ul>
        </div>
        <div className="rounded-3xl bg-navy-900 p-8 text-white">
          <p className="text-xs font-semibold uppercase tracking-widest text-teal-300">The vision</p>
          <h2 className="mt-3 text-2xl font-bold">One platform that keeps people safe and helps cities get safer.</h2>
          <p className="mt-5 text-navy-100">
            SAFE SENSE doesn't just show where danger may exist. It identifies the factors creating unsafe environments, routes people
            around them, and gives authorities the evidence to fix them — measuring real improvement, not closed tickets.
          </p>
          <div className="mt-6 flex items-center gap-4 rounded-2xl bg-white/5 p-4">
            <TrendingUp className="h-8 w-8 shrink-0 text-teal-300" aria-hidden="true" />
            <p className="text-sm text-navy-100">
              Example: a corridor's night-time score went from <span className="font-bold text-danger-100">38</span> to{' '}
              <span className="font-bold text-teal-300">78</span> after lights were repaired.
            </p>
          </div>
        </div>
      </section>

      {/* pillars */}
      <section id="pillars" className="bg-surface py-20">
        <div className="mx-auto max-w-6xl px-5">
          <div className="max-w-2xl">
            <p className="text-xs font-semibold uppercase tracking-widest text-teal-700">Three pillars</p>
            <h2 className="mt-2 text-3xl font-bold">Everything a safer journey needs</h2>
          </div>
          <div className="mt-10 grid gap-5 md:grid-cols-3">
            {PILLARS.map((p) => (
              <div key={p.title} className="rounded-3xl border border-navy-100 bg-white p-7 shadow-card">
                <span className="flex h-12 w-12 items-center justify-center rounded-2xl bg-teal-50 text-teal-700">
                  <p.icon className="h-6 w-6" aria-hidden="true" />
                </span>
                <h3 className="mt-5 text-lg font-semibold">{p.title}</h3>
                <p className="mt-2 text-sm text-navy-600">{p.text}</p>
                <ul className="mt-5 space-y-2">
                  {p.points.map((pt) => (
                    <li key={pt} className="flex items-center gap-2 text-sm font-medium text-navy-800">
                      <CheckCircle2 className="h-4 w-4 text-teal-600" aria-hidden="true" /> {pt}
                    </li>
                  ))}
                </ul>
              </div>
            ))}
          </div>
          <div className="mt-6 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            {[
              { i: Siren, t: 'SOS in one tap', d: '5-second cancel window, then guardians are alerted.' },
              { i: Mic, t: 'Voice Guardian', d: 'Say your secret safe word to raise SOS hands-free.' },
              { i: Moon, t: 'Sleep Protection', d: 'Check-ins and route-deviation alerts on night rides.' },
              { i: Navigation, t: 'AI Safe Route', d: 'Recommends the safer path, not just the shortest.' },
            ].map((f) => (
              <div key={f.t} className="flex gap-3 rounded-2xl bg-white p-4 shadow-card">
                <f.i className="mt-0.5 h-5 w-5 shrink-0 text-teal-600" aria-hidden="true" />
                <div>
                  <p className="text-sm font-semibold">{f.t}</p>
                  <p className="text-xs text-navy-500">{f.d}</p>
                </div>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* score explainer */}
      <section id="score" className="mx-auto max-w-6xl px-5 py-20">
        <div className="max-w-2xl">
          <p className="text-xs font-semibold uppercase tracking-widest text-teal-700">From data to a safer decision</p>
          <h2 className="mt-2 text-3xl font-bold">A score you can understand</h2>
          <p className="mt-3 text-navy-600">
            Eight signals — location, time, lighting, crowd activity, incident history, infrastructure, emergency access and community
            reports — become one 0–100 score. Every score comes with the reasons behind it.
          </p>
        </div>
        <div className="mt-10 grid gap-5 md:grid-cols-3">
          {EXAMPLES.map((e) => (
            <div key={e.score} className="flex flex-col items-center rounded-3xl border border-navy-100 bg-white p-6 text-center shadow-card">
              <ScoreGauge score={e.score} size={170} />
              <p className="mt-3 text-sm font-semibold text-navy-900">{e.place}</p>
              <ul className="mt-3 space-y-1 text-sm text-navy-600">
                {e.factors.map((f) => (
                  <li key={f}>{f}</li>
                ))}
              </ul>
              <p className="mt-4 rounded-xl bg-surface px-3 py-2 text-xs font-medium text-navy-700">{e.verdict}</p>
            </div>
          ))}
        </div>
        <div className="mt-6 flex flex-wrap justify-center gap-3 text-xs font-medium">
          <span className="rounded-full bg-safe-50 px-3 py-1 text-safe-700">70–100 Relatively Safe</span>
          <span className="rounded-full bg-caution-50 px-3 py-1 text-caution-700">40–69 Exercise Caution</span>
          <span className="rounded-full bg-danger-50 px-3 py-1 text-danger-700">0–39 High Risk</span>
        </div>
      </section>

      {/* audiences */}
      <section className="bg-surface py-16">
        <div className="mx-auto max-w-6xl px-5">
          <h2 className="text-center text-2xl font-bold">Who benefits</h2>
          <div className="mt-8 grid grid-cols-2 gap-3 sm:grid-cols-4">
            {AUDIENCES.map((a) => (
              <div key={a.label} className="flex items-center gap-3 rounded-2xl bg-white p-4 shadow-card">
                <a.icon className="h-5 w-5 text-teal-600" aria-hidden="true" />
                <span className="text-sm font-semibold">{a.label}</span>
              </div>
            ))}
          </div>
          <p className="mt-6 text-center text-sm text-navy-500">Citizens · Community · Authorities</p>
        </div>
      </section>

      {/* flow */}
      <section id="flow" className="mx-auto max-w-6xl px-5 py-20">
        <div className="max-w-2xl">
          <p className="text-xs font-semibold uppercase tracking-widest text-teal-700">How it works</p>
          <h2 className="mt-2 text-3xl font-bold">Report → Verify → Track → Resolve</h2>
        </div>
        <ol className="mt-10 grid gap-5 md:grid-cols-4">
          {FLOW.map((f, i) => (
            <li key={f.title} className="relative rounded-3xl border border-navy-100 bg-white p-6 shadow-card">
              <span className="absolute right-5 top-5 text-4xl font-bold text-navy-100">{i + 1}</span>
              <span className="flex h-11 w-11 items-center justify-center rounded-2xl bg-navy-900 text-teal-300">
                <f.icon className="h-5 w-5" aria-hidden="true" />
              </span>
              <h3 className="mt-4 font-semibold">{f.title}</h3>
              <p className="mt-1 text-sm text-navy-600">{f.text}</p>
            </li>
          ))}
        </ol>
      </section>

      {/* motto */}
      <section className="bg-navy-950 py-14 text-center text-white">
        <p className="mx-auto max-w-4xl px-5 text-lg font-bold uppercase tracking-[0.15em] sm:text-2xl">
          People report. <span className="text-teal-300">AI understands.</span> Government acts.{' '}
          <span className="text-teal-300">SAFE SENSE improves.</span>
        </p>
      </section>

      {/* tech */}
      <section id="tech" className="mx-auto max-w-6xl px-5 py-20">
        <div className="max-w-2xl">
          <p className="text-xs font-semibold uppercase tracking-widest text-teal-700">Technology</p>
          <h2 className="mt-2 text-3xl font-bold">Built on an open, proven stack</h2>
          <p className="mt-3 text-sm text-navy-600">Client → Spring Boot REST + JWT → Safety Intelligence Engine → PostgreSQL → Government dashboard.</p>
        </div>
        <div className="mt-10 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {TECH.map((t) => (
            <div key={t.name} className="flex gap-4 rounded-2xl border border-navy-100 p-5">
              <t.icon className="mt-0.5 h-6 w-6 shrink-0 text-teal-600" aria-hidden="true" />
              <div>
                <p className="font-semibold">{t.name}</p>
                <p className="text-sm text-navy-500">{t.text}</p>
              </div>
            </div>
          ))}
        </div>
      </section>

      {/* CTA */}
      <section className="px-5 pb-20">
        <div className="mx-auto flex max-w-6xl flex-col items-center gap-6 rounded-3xl bg-gradient-to-br from-teal-600 to-navy-800 px-6 py-14 text-center text-white">
          <h2 className="text-3xl font-bold">Make your next journey a safer one</h2>
          <p className="max-w-xl text-white/85">Create a free account, add your Guardian Circle and check the safety of any place in seconds.</p>
          <div className="flex flex-wrap justify-center gap-3">
            <Link to={appHome || '/register'} className="rounded-xl bg-white px-5 py-3 font-semibold text-navy-900 hover:bg-navy-50">
              {appHome ? 'Open the app' : 'Create account'}
            </Link>
            {!appHome && (
              <Link to="/login" className="rounded-xl border border-white/30 px-5 py-3 font-semibold hover:bg-white/10">
                Log in with a demo account
              </Link>
            )}
          </div>
        </div>
      </section>

      <footer className="border-t border-navy-100 py-8">
        <div className="mx-auto flex max-w-6xl flex-col items-center justify-between gap-3 px-5 text-sm text-navy-500 sm:flex-row">
          <Logo />
          <p>Predict. Prevent. Protect. Improve. · Map data © OpenStreetMap contributors</p>
        </div>
      </footer>
    </div>
  );
}
