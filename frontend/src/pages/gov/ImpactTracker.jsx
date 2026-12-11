import { useCallback, useEffect, useMemo, useState } from 'react';
import { Bar, BarChart, CartesianGrid, LabelList, Legend, Line, LineChart, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { ArrowRight, TrendingUp } from 'lucide-react';
import Card, { CardHeader } from '../../components/ui/Card.jsx';
import { EmptyState, ErrorBanner, Skeleton } from '../../components/ui/Feedback.jsx';
import ImpactPanel from '../../components/ImpactPanel.jsx';
import { govApi } from '../../api/services.js';
import { errorMessage } from '../../api/client.js';
import { SERIES, axisProps, gridProps, legendProps, tooltipProps } from '../../utils/chart.js';
import { formatDate } from '../../utils/format.js';

/** Impact Tracker: before/after safety scores for every intervention, and corridor score history. */
export default function ImpactTracker() {
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const [seriesKey, setSeriesKey] = useState(null);

  const load = useCallback(async () => {
    setError('');
    try {
      const d = await govApi.impact();
      setData(d);
      const withIntervention = d.series.find((s) => s.interventionAt) || d.series[0];
      setSeriesKey(withIntervention?.label || null);
    } catch (e) {
      setError(errorMessage(e, 'Could not load impact data'));
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const bars = useMemo(
    () => (data?.measurements || []).slice(0, 8).reverse().map((m) => ({ name: m.title.length > 22 ? `${m.title.slice(0, 21)}…` : m.title, before: m.beforeScore, after: m.afterScore })),
    [data],
  );
  const series = data?.series.find((s) => s.label === seriesKey);
  const interventionDate = series?.interventionAt ? new Date(series.interventionAt).toISOString().slice(0, 10) : null;
  const linePoints = (series?.points || []).map((p) => ({ ...p, label: p.date.slice(5) }));

  if (error && !data) return <ErrorBanner message={error} onRetry={load} />;
  if (!data) return <div className="space-y-4"><Skeleton className="h-48" /><Skeleton className="h-72" /></div>;

  const latest = data.measurements.find((m) => m.corridorId) || data.measurements[0];

  return (
    <div className="space-y-6">
      <div>
        <h1 className="page-title">Impact tracker</h1>
        <p className="muted">Did the fix make the place safer? Each intervention is scored at the same night hour before and after.</p>
      </div>

      {data.measurements.length === 0 ? (
        <EmptyState icon={TrendingUp} title="No interventions measured yet" message="Resolve a corridor or a streetlight / road report to record a before → after score." />
      ) : (
        <>
          <ImpactPanel impact={latest} summary={data.summary} />

          <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
            {[
              { l: 'Interventions measured', v: data.summary.interventions },
              { l: 'Average before', v: data.summary.avgBefore },
              { l: 'Average after', v: data.summary.avgAfter },
              { l: 'Best improvement', v: `+${data.summary.bestGain}` },
            ].map((s) => (
              <Card key={s.l}>
                <p className="text-xs font-medium text-navy-500">{s.l}</p>
                <p className="mt-1 text-2xl font-bold tabular-nums text-navy-900">{s.v}</p>
              </Card>
            ))}
          </div>

          <div className="grid gap-4 lg:grid-cols-2">
            <Card>
              <CardHeader title="Before vs after, by intervention" subtitle="Engine safety score at 22:00 (0–100)" />
              <div className="h-80">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={bars} layout="vertical" margin={{ top: 0, right: 28, left: 8, bottom: 0 }} barGap={2} barSize={12}>
                    <CartesianGrid {...gridProps} horizontal={false} vertical />
                    <XAxis type="number" domain={[0, 100]} {...axisProps} />
                    <YAxis type="category" dataKey="name" width={150} {...axisProps} />
                    <Tooltip {...tooltipProps} />
                    <Legend {...legendProps} verticalAlign="top" />
                    <Bar dataKey="before" name="Before" fill={SERIES[0]} radius={[0, 4, 4, 0]}>
                      <LabelList dataKey="before" position="right" style={{ fontSize: 11, fill: '#233b69' }} />
                    </Bar>
                    <Bar dataKey="after" name="After" fill={SERIES[1]} radius={[0, 4, 4, 0]}>
                      <LabelList dataKey="after" position="right" style={{ fontSize: 11, fill: '#233b69' }} />
                    </Bar>
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </Card>

            <Card>
              <CardHeader title="Corridor score over time" subtitle="Weekly night-time score; dashed line marks the intervention"
                action={
                  data.series.length > 1 && (
                    <select value={seriesKey || ''} onChange={(e) => setSeriesKey(e.target.value)} className="input w-auto py-1.5 text-xs" aria-label="Corridor">
                      {data.series.map((s) => <option key={s.label} value={s.label}>{s.name}</option>)}
                    </select>
                  )
                } />
              {linePoints.length === 0 ? (
                <p className="py-10 text-center text-sm text-navy-500">No history recorded for this corridor yet.</p>
              ) : (
                <div className="h-80">
                  <ResponsiveContainer width="100%" height="100%">
                    <LineChart data={linePoints} margin={{ top: 16, right: 16, left: -16, bottom: 0 }}>
                      <CartesianGrid {...gridProps} />
                      <XAxis dataKey="date" tickFormatter={(d) => d.slice(5)} {...axisProps} />
                      <YAxis domain={[0, 100]} {...axisProps} />
                      <Tooltip {...tooltipProps} cursor={{ stroke: '#94acd4', strokeWidth: 1 }} formatter={(v) => [v, 'Night score']} labelFormatter={(d) => formatDate(d)} />
                      <ReferenceLine y={70} stroke="#16a34a" strokeDasharray="4 4" label={{ value: 'Safe 70', position: 'insideTopRight', fontSize: 10, fill: '#166534' }} />
                      <ReferenceLine y={40} stroke="#dc2626" strokeDasharray="4 4" label={{ value: 'High risk < 40', position: 'insideBottomRight', fontSize: 10, fill: '#991b1b' }} />
                      {interventionDate && linePoints.some((p) => p.date >= interventionDate) && (
                        <ReferenceLine x={linePoints.find((p) => p.date >= interventionDate)?.date} stroke="#13203d" strokeDasharray="3 3" label={{ value: 'Fix', position: 'top', fontSize: 11, fill: '#13203d' }} />
                      )}
                      <Line type="monotone" dataKey="score" name="Night score" stroke={SERIES[1]} strokeWidth={2} dot={{ r: 4, strokeWidth: 2, stroke: '#fff', fill: SERIES[1] }} activeDot={{ r: 5 }} />
                    </LineChart>
                  </ResponsiveContainer>
                </div>
              )}
            </Card>
          </div>

          <Card padded={false} className="overflow-hidden">
            <div className="px-5 pt-5"><CardHeader title="All interventions" /></div>
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="bg-navy-50 text-xs uppercase tracking-wider text-navy-500">
                  <tr>
                    <th scope="col" className="px-5 py-3">Intervention</th>
                    <th scope="col" className="px-5 py-3">Before</th>
                    <th scope="col" className="px-5 py-3">After</th>
                    <th scope="col" className="px-5 py-3">Change</th>
                    <th scope="col" className="px-5 py-3">Measured</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-navy-100">
                  {data.measurements.map((m) => (
                    <tr key={m.id}>
                      <td className="px-5 py-3">
                        <p className="font-semibold text-navy-900">{m.title}</p>
                        <p className="max-w-md text-xs text-navy-500">{m.intervention}</p>
                      </td>
                      <td className="px-5 py-3 font-semibold tabular-nums text-navy-700">{m.beforeScore}</td>
                      <td className="px-5 py-3 font-semibold tabular-nums text-navy-900">{m.afterScore}</td>
                      <td className={`px-5 py-3 font-bold tabular-nums ${m.improvement >= 0 ? 'text-safe-700' : 'text-danger-700'}`}>
                        <span className="inline-flex items-center gap-1">
                          <ArrowRight className={`h-3.5 w-3.5 ${m.improvement >= 0 ? '-rotate-45' : 'rotate-45'}`} aria-hidden="true" />
                          {m.improvement >= 0 ? `+${m.improvement}` : m.improvement}
                        </span>
                      </td>
                      <td className="px-5 py-3 text-xs text-navy-500">{formatDate(m.measuredAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </Card>
        </>
      )}
    </div>
  );
}
