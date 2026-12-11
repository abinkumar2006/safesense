import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Bar, BarChart, CartesianGrid, Legend, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { AlertTriangle, ArrowRight, CheckCircle2, Clock, FileWarning, Gauge, Lightbulb, Route as RouteIcon, Siren } from 'lucide-react';
import Card, { CardHeader } from '../../components/ui/Card.jsx';
import Badge from '../../components/ui/Badge.jsx';
import { ErrorBanner, Skeleton } from '../../components/ui/Feedback.jsx';
import { ScorePill } from '../../components/ui/ScoreGauge.jsx';
import ImpactPanel from '../../components/ImpactPanel.jsx';
import { govApi } from '../../api/services.js';
import { errorMessage } from '../../api/client.js';
import { STATUS_TONE } from '../../utils/constants.js';
import { SERIES, SINGLE, axisProps, gridProps, legendProps, tooltipProps } from '../../utils/chart.js';
import { bandOf } from '../../utils/score.js';
import { hourLabel, timeAgo } from '../../utils/format.js';

function Kpi({ icon: Icon, label, value, sub, tone = 'navy' }) {
  const tones = {
    navy: 'bg-navy-50 text-navy-700',
    teal: 'bg-teal-50 text-teal-700',
    danger: 'bg-danger-50 text-danger-700',
    safe: 'bg-safe-50 text-safe-700',
    caution: 'bg-caution-50 text-caution-700',
  };
  return (
    <Card className="flex flex-col items-start gap-2 sm:flex-row sm:gap-3">
      <span className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-xl sm:h-10 sm:w-10 ${tones[tone]}`}>
        <Icon className="h-5 w-5" aria-hidden="true" />
      </span>
      <div className="min-w-0">
        <p className="text-xs font-medium text-navy-500">{label}</p>
        <p className="mt-0.5 whitespace-nowrap text-xl font-bold tabular-nums text-navy-900 sm:text-2xl">{value}</p>
        {sub && <p className="text-xs text-navy-400">{sub}</p>}
      </div>
    </Card>
  );
}

export default function GovDashboard() {
  const [data, setData] = useState(null);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setError('');
    try {
      setData(await govApi.dashboard());
    } catch (e) {
      setError(errorMessage(e, 'Could not load the dashboard'));
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  if (error && !data) return <ErrorBanner message={error} onRetry={load} />;
  if (!data) {
    return (
      <div className="space-y-5">
        <Skeleton className="h-8 w-64" />
        <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">{Array.from({ length: 8 }).map((_, i) => <Skeleton key={i} className="h-24" />)}</div>
        <Skeleton className="h-56" />
      </div>
    );
  }

  const k = data.kpis;
  const avgBand = bandOf(k.avgSafetyScore);
  const trend = data.trend.map((t) => ({ ...t, label: t.date.slice(5) }));
  const areas = data.scoreByArea.slice(0, 10);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="page-title">City safety overview</h1>
          <p className="muted">Live engine data · now {hourLabel(data.currentHour)}</p>
        </div>
        <Link to="/gov/issues" className="inline-flex items-center gap-1 text-sm font-semibold text-teal-700 hover:underline">
          Open issue queue <ArrowRight className="h-4 w-4" aria-hidden="true" />
        </Link>
      </div>

      <div className="grid grid-cols-2 gap-3 sm:gap-4 lg:grid-cols-4">
        <Kpi icon={FileWarning} label="Open reports" value={k.openReports} tone="navy" />
        <Kpi icon={AlertTriangle} label="High-risk zones (night)" value={k.highRiskZones} sub="grid cells scoring < 40 at 22:00" tone="danger" />
        <Kpi icon={Gauge} label="Avg city safety score" value={k.avgSafetyScore} sub={avgBand.label} tone={k.avgSafetyScore >= 70 ? 'safe' : k.avgSafetyScore >= 40 ? 'caution' : 'danger'} />
        <Kpi icon={CheckCircle2} label="Resolved this month" value={k.resolvedThisMonth} tone="safe" />
        <Kpi icon={Clock} label="Avg resolution time" value={`${k.avgResolutionHours} h`} sub={`≈ ${(k.avgResolutionHours / 24).toFixed(1)} days`} tone="teal" />
        <Kpi icon={RouteIcon} label="Open high-risk corridors" value={k.openCorridors} tone="danger" />
        <Kpi icon={Siren} label="Active SOS alerts" value={k.activeSos} tone={k.activeSos > 0 ? 'danger' : 'navy'} />
        <Kpi icon={Lightbulb} label="Faulty streetlights" value={k.faultyStreetlights} tone="caution" />
      </div>

      {data.latestImpact && (
        <div className="grid gap-4 lg:grid-cols-[1.6fr_1fr]">
          <ImpactPanel impact={data.latestImpact} summary={data.impactSummary} />
          <Card className="flex flex-col justify-between">
            <div>
              <h2 className="font-semibold text-navy-900">Why this matters</h2>
              <p className="mt-2 text-sm text-navy-600">
                Closing a ticket isn't proof that a street got safer. SAFE SENSE re-scores the place at the same night hour after every
                fix, so you can show residents the measured change.
              </p>
            </div>
            <Link to="/gov/impact" className="mt-4 inline-flex items-center gap-1 text-sm font-semibold text-teal-700 hover:underline">
              See all interventions <ArrowRight className="h-4 w-4" aria-hidden="true" />
            </Link>
          </Card>
        </div>
      )}

      <div className="grid gap-4 lg:grid-cols-2">
        <Card>
          <CardHeader title="Reports by category" subtitle="All reports" />
          <div className="h-64">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={data.reportsByCategory} layout="vertical" margin={{ top: 0, right: 16, left: 8, bottom: 0 }} barSize={16}>
                <CartesianGrid {...gridProps} horizontal={false} vertical />
                <XAxis type="number" allowDecimals={false} {...axisProps} />
                <YAxis type="category" dataKey="label" width={130} {...axisProps} />
                <Tooltip {...tooltipProps} formatter={(v) => [v, 'Reports']} />
                <Bar dataKey="count" fill={SINGLE} radius={[0, 4, 4, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </Card>

        <Card>
          <CardHeader title="Reported vs resolved, last 30 days" subtitle="Reports per day" />
          <div className="h-64">
            <ResponsiveContainer width="100%" height="100%">
              <LineChart data={trend} margin={{ top: 8, right: 12, left: -16, bottom: 0 }}>
                <CartesianGrid {...gridProps} />
                <XAxis dataKey="label" {...axisProps} interval={6} />
                <YAxis allowDecimals={false} {...axisProps} />
                <Tooltip {...tooltipProps} cursor={{ stroke: '#94acd4', strokeWidth: 1 }} />
                <Legend {...legendProps} />
                <Line type="monotone" dataKey="reported" name="Reported" stroke={SERIES[0]} strokeWidth={2} dot={false} activeDot={{ r: 4 }} />
                <Line type="monotone" dataKey="resolved" name="Resolved" stroke={SERIES[1]} strokeWidth={2} dot={false} activeDot={{ r: 4 }} />
              </LineChart>
            </ResponsiveContainer>
          </div>
        </Card>

        <Card>
          <CardHeader title="Safety score by area" subtitle="Engine score at each zone centre, day (13:00) vs night (22:00)" />
          <div className="h-72">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={areas} margin={{ top: 8, right: 8, left: -16, bottom: 0 }} barGap={2} barSize={10}>
                <CartesianGrid {...gridProps} />
                <XAxis dataKey="area" {...axisProps} interval={0} angle={-30} textAnchor="end" height={70} />
                <YAxis domain={[0, 100]} {...axisProps} />
                <Tooltip {...tooltipProps} />
                <Legend {...legendProps} verticalAlign="top" />
                <Bar dataKey="night" name="Night (22:00)" fill={SERIES[0]} radius={[4, 4, 0, 0]} />
                <Bar dataKey="day" name="Day (13:00)" fill={SERIES[1]} radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </Card>

        <Card>
          <CardHeader title="Average resolution time" subtitle="Hours from report to resolution, by category" />
          {data.resolutionByCategory.length === 0 ? (
            <p className="py-10 text-center text-sm text-navy-500">No resolved reports yet.</p>
          ) : (
            <div className="h-72">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={data.resolutionByCategory} margin={{ top: 8, right: 8, left: -16, bottom: 0 }} barSize={22}>
                  <CartesianGrid {...gridProps} />
                  <XAxis dataKey="label" {...axisProps} interval={0} angle={-20} textAnchor="end" height={60} />
                  <YAxis {...axisProps} />
                  <Tooltip {...tooltipProps} formatter={(v) => [`${v} h`, 'Avg time']} />
                  <Bar dataKey="avgHours" fill={SINGLE} radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </Card>
      </div>

      <Card>
        <CardHeader title="Top priority issues" subtitle="Ranked by severity, duplicates, upvotes, incident history and night-time risk"
          action={<Link to="/gov/issues" className="text-sm font-semibold text-teal-700 hover:underline">View all</Link>} />
        <ul className="divide-y divide-navy-100">
          {data.topIssues.map((r, i) => (
            <li key={r.id}>
              <Link to={`/gov/issues?focus=${r.id}`} className="flex items-center gap-3 py-3 hover:bg-navy-50/60">
                <span className="w-6 text-center text-sm font-bold text-navy-400">{i + 1}</span>
                <ScorePill score={r.nightScore} />
                <div className="min-w-0 flex-1">
                  <p className="truncate text-sm font-semibold text-navy-900">{r.categoryLabel} · {r.areaName || 'Unknown area'}</p>
                  <p className="truncate text-xs text-navy-500">{r.description}</p>
                </div>
                <div className="hidden text-right sm:block">
                  <Badge tone={STATUS_TONE[r.status]}>{r.statusLabel}</Badge>
                  <p className="mt-1 text-[11px] text-navy-400">{timeAgo(r.createdAt)}</p>
                </div>
                <span className="w-14 text-right text-sm font-bold tabular-nums text-navy-800" title="Priority score">{Math.round(r.priorityScore)}</span>
              </Link>
            </li>
          ))}
        </ul>
        <p className="mt-2 text-xs text-navy-400">Coloured pill = engine safety score at the spot at 22:00.</p>
      </Card>
    </div>
  );
}
