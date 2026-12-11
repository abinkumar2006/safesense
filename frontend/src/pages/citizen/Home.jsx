import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { Bar, BarChart, Cell, ReferenceLine, ResponsiveContainer, Tooltip, XAxis } from 'recharts';
import { ChevronDown, Crosshair, LifeBuoy, MapPinned, Moon, Navigation, PlusCircle, Radio, RefreshCw, Siren, Users } from 'lucide-react';
import Card, { CardHeader } from '../../components/ui/Card.jsx';
import ScoreGauge from '../../components/ui/ScoreGauge.jsx';
import Button from '../../components/ui/Button.jsx';
import { ErrorBanner, Skeleton } from '../../components/ui/Feedback.jsx';
import FactorList from '../../components/FactorList.jsx';
import { ShareLinkBox, ShareLiveModal } from '../../components/ShareLive.jsx';
import { useAuth } from '../../context/AuthContext.jsx';
import { useSafety } from '../../context/SafetyContext.jsx';
import { useGeolocation } from '../../hooks/useGeolocation.js';
import { safetyApi } from '../../api/services.js';
import { errorMessage } from '../../api/client.js';
import { bandOf, scoreColor } from '../../utils/score.js';
import { hourLabel } from '../../utils/format.js';
import { DEMO_CENTER } from '../../utils/constants.js';

function greeting() {
  const h = new Date().getHours();
  if (h < 12) return 'Good morning';
  if (h < 17) return 'Good afternoon';
  return 'Good evening';
}

function distanceKm(a, b) {
  const R = 6371;
  const dLat = ((b.lat - a.lat) * Math.PI) / 180;
  const dLng = ((b.lng - a.lng) * Math.PI) / 180;
  const x = Math.sin(dLat / 2) ** 2 + Math.cos((a.lat * Math.PI) / 180) * Math.cos((b.lat * Math.PI) / 180) * Math.sin(dLng / 2) ** 2;
  return 2 * R * Math.asin(Math.sqrt(x));
}

export default function Home() {
  const { user } = useAuth();
  const { requestSos, share, journeyLive, journey } = useSafety();
  const { position, status, usingFallback, locate, applyDemo } = useGeolocation();
  const [score, setScore] = useState(null);
  const [timeline, setTimeline] = useState(null);
  const [error, setError] = useState('');
  const [showAll, setShowAll] = useState(false);
  const [shareOpen, setShareOpen] = useState(false);

  const load = useCallback(async () => {
    if (!position) return;
    setError('');
    try {
      const [s, t] = await Promise.all([safetyApi.score(position.lat, position.lng), safetyApi.timeline(position.lat, position.lng)]);
      setScore(s);
      setTimeline(t);
    } catch (e) {
      setError(errorMessage(e, 'Could not load the safety score'));
    }
  }, [position]);

  useEffect(() => {
    setScore(null);
    load();
  }, [load]);

  const farFromDemo = position && !usingFallback && distanceKm(position, DEMO_CENTER) > 25;
  const chartData = useMemo(() => (timeline?.hours || []).map((h) => ({ ...h, label: hourLabel(h.hour) })), [timeline]);

  const actions = [
    { to: '/app/route', icon: Navigation, label: 'Safe route', desc: 'Safer path, not just shorter' },
    { onClick: () => setShareOpen(true), icon: Radio, label: share?.id ? 'Sharing live' : 'Share live location', desc: share?.id ? 'Tap to view link' : 'Send a tracking link' },
    { to: '/app/report', icon: PlusCircle, label: 'Report an issue', desc: 'Lights, roads, unsafe spots' },
    { to: '/app/help', icon: LifeBuoy, label: 'Nearby help', desc: 'Police, hospitals, fire' },
    { to: '/app/journey', icon: Moon, label: 'Sleep Protection', desc: journeyLive ? 'Journey protected' : 'For night travel' },
    { to: '/app/guardians', icon: Users, label: 'Guardian Circle', desc: 'Who gets your alerts' },
  ];

  return (
    <div className="space-y-5">
      <div>
        <p className="text-sm text-navy-500">{greeting()},</p>
        <h1 className="page-title">{user?.fullName?.split(' ')[0]} — stay safe out there</h1>
      </div>

      {(usingFallback || farFromDemo) && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-caution-500/30 bg-caution-50 px-4 py-3 text-sm text-caution-700">
          <span>
            {usingFallback
              ? status === 'denied'
                ? 'Location permission is blocked — showing the demo location (Chennai Central).'
                : 'Your location is unavailable — showing the demo location (Chennai Central).'
              : 'Demo data covers central Chennai. Switch to the demo location to see rich results.'}
          </span>
          <span className="flex gap-2">
            {farFromDemo && (
              <button type="button" onClick={applyDemo} className="font-semibold underline underline-offset-2">
                Use demo location
              </button>
            )}
            {usingFallback && (
              <button type="button" onClick={locate} className="inline-flex items-center gap-1 font-semibold underline underline-offset-2">
                <Crosshair className="h-3.5 w-3.5" aria-hidden="true" /> Try again
              </button>
            )}
          </span>
        </div>
      )}

      <div className="grid gap-5 lg:grid-cols-[1.25fr_1fr]">
        <Card>
          <CardHeader
            title="Safety where you are"
            subtitle={score ? `${score.areaName ? `${score.areaName} · ` : ''}Now, ${hourLabel(score.hour)}` : 'Checking your surroundings…'}
            icon={MapPinned}
            action={
              <Button variant="ghost" size="icon" onClick={load} aria-label="Refresh score">
                <RefreshCw className="h-4 w-4" />
              </Button>
            }
          />
          <ErrorBanner message={error} onRetry={load} />
          {!score && !error ? (
            <div className="flex flex-col items-center gap-3 py-4">
              <Skeleton className="h-24 w-44" />
              <Skeleton className="h-4 w-3/4" />
              <Skeleton className="h-4 w-1/2" />
            </div>
          ) : score ? (
            <>
              <div className="flex flex-col items-center gap-4 sm:flex-row sm:items-center">
                <ScoreGauge score={score.score} size={170} />
                <div className={`flex-1 rounded-2xl p-4 ${bandOf(score.score).bg}`}>
                  <p className="text-xs font-semibold uppercase tracking-wider text-navy-500">Why this score</p>
                  <p className={`mt-1 text-sm font-semibold ${bandOf(score.score).text}`}>{score.headline}</p>
                </div>
              </div>
              <div className="mt-5">
                <FactorList factors={score.factors} limit={showAll ? undefined : 4} />
                <button
                  type="button"
                  onClick={() => setShowAll((s) => !s)}
                  className="mt-3 inline-flex items-center gap-1 text-sm font-medium text-teal-700 hover:text-teal-800"
                  aria-expanded={showAll}
                >
                  {showAll ? 'Show fewer factors' : 'Show all 8 factors'}
                  <ChevronDown className={`h-4 w-4 transition ${showAll ? 'rotate-180' : ''}`} aria-hidden="true" />
                </button>
              </div>
            </>
          ) : null}
        </Card>

        <div className="space-y-5">
          <Card className="overflow-hidden">
            <div className="flex items-center gap-4">
              <button
                type="button"
                onClick={() => requestSos('MANUAL')}
                className="relative flex h-24 w-24 shrink-0 items-center justify-center rounded-full bg-danger-600 text-xl font-extrabold text-white shadow-sos transition hover:bg-danger-700 active:scale-95"
                aria-label="Send SOS emergency alert"
              >
                <span className="absolute inset-0 animate-pulse-ring rounded-full bg-danger-500/40" aria-hidden="true" />
                <span className="relative">SOS</span>
              </button>
              <div>
                <h2 className="flex items-center gap-1.5 font-semibold text-navy-900">
                  <Siren className="h-4 w-4 text-danger-600" aria-hidden="true" /> Emergency SOS
                </h2>
                <p className="mt-1 text-sm text-navy-500">
                  One tap starts a 5-second countdown, then shares your live location with your Guardian Circle.
                </p>
              </div>
            </div>
          </Card>

          {share?.id && (
            <Card>
              <CardHeader title={share.purpose === 'SOS' ? 'Emergency share active' : 'You are sharing your location'} icon={Radio} />
              <ShareLinkBox url={share.url} />
            </Card>
          )}
          {journeyLive && journey && (
            <Link to="/app/journey" className="block rounded-2xl bg-navy-900 p-4 text-white shadow-card hover:bg-navy-800">
              <p className="flex items-center gap-2 text-sm font-semibold">
                <Moon className="h-4 w-4 text-teal-300" aria-hidden="true" /> Sleep Protection is on
              </p>
              <p className="mt-1 text-xs text-navy-200">Heading to {journey.destName} · tap to view</p>
            </Link>
          )}

          <div className="grid grid-cols-2 gap-3">
            {actions.map((a) => {
              const inner = (
                <>
                  <a.icon className="h-5 w-5 text-teal-600" aria-hidden="true" />
                  <span className="mt-2 block text-sm font-semibold text-navy-900">{a.label}</span>
                  <span className="block text-xs text-navy-500">{a.desc}</span>
                </>
              );
              const cls = 'rounded-2xl border border-navy-100 bg-white p-4 text-left shadow-card transition hover:border-teal-300 hover:shadow-lift';
              return a.to ? (
                <Link key={a.label} to={a.to} className={cls}>
                  {inner}
                </Link>
              ) : (
                <button key={a.label} type="button" onClick={a.onClick} className={cls}>
                  {inner}
                </button>
              );
            })}
          </div>
        </div>
      </div>

      {chartData.length > 0 && (
        <Card>
          <CardHeader title="How safety changes through the day here" subtitle="Engine score for each hour at your current location" />
          <div className="h-48 w-full">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={chartData} margin={{ top: 8, right: 4, left: 4, bottom: 0 }}>
                <XAxis dataKey="hour" tickFormatter={(h) => (h % 6 === 0 ? hourLabel(h) : '')} tick={{ fontSize: 11, fill: '#5f80b8' }} axisLine={false} tickLine={false} interval={0} />
                <Tooltip cursor={{ fill: '#f1f5fb' }} formatter={(v) => [v, 'Score']} labelFormatter={(h) => hourLabel(h)} />
                <ReferenceLine x={timeline.currentHour} stroke="#13203d" strokeDasharray="3 3" />
                <Bar dataKey="score" radius={[4, 4, 0, 0]}>
                  {chartData.map((d) => (
                    <Cell key={d.hour} fill={scoreColor(d.score)} fillOpacity={d.hour === timeline.currentHour ? 1 : 0.75} />
                  ))}
                </Bar>
              </BarChart>
            </ResponsiveContainer>
          </div>
        </Card>
      )}

      <ShareLiveModal open={shareOpen} onClose={() => setShareOpen(false)} />
    </div>
  );
}
