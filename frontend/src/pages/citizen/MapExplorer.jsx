import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Circle, CircleMarker, Marker, Polyline, Popup, Rectangle } from 'react-leaflet';
import { Bar, BarChart, Cell, ReferenceLine, ResponsiveContainer, Tooltip, XAxis } from 'recharts';
import { Activity, Building2, Construction, Grid3X3, Layers, Lightbulb, Loader2, MapPin, Siren, Users, X } from 'lucide-react';
import BaseMap, { BoundsWatcher, InvalidateOnResize, Recenter, meIcon, pinIcon } from '../../components/map/BaseMap.jsx';
import ScoreGauge from '../../components/ui/ScoreGauge.jsx';
import FactorList from '../../components/FactorList.jsx';
import { Skeleton } from '../../components/ui/Feedback.jsx';
import { reportApi, safetyApi } from '../../api/services.js';
import { errorMessage } from '../../api/client.js';
import { useToast } from '../../context/ToastContext.jsx';
import { useGeolocation } from '../../hooks/useGeolocation.js';
import { bandOf, scoreColor } from '../../utils/score.js';
import { hourLabel } from '../../utils/format.js';
import { FACILITY_LABEL } from '../../utils/constants.js';

const LAYERS = [
  { key: 'risk', label: 'Risk grid', icon: Grid3X3 },
  { key: 'lights', label: 'Streetlights', icon: Lightbulb },
  { key: 'incidents', label: 'Incident hotspots', icon: Activity },
  { key: 'zones', label: 'Crowd / isolation', icon: Users },
  { key: 'issues', label: 'Infrastructure', icon: Construction },
  { key: 'facilities', label: 'Emergency', icon: Siren },
  { key: 'reports', label: 'Reports', icon: Building2 },
];

const FACILITY_GLYPH = { POLICE: 'P', HOSPITAL: '+', FIRE: 'F' };
const FACILITY_COLOR = { POLICE: '#233b69', HOSPITAL: '#0c837b', FIRE: '#b45309' };

function diagonalKm(b) {
  const dLat = (b.maxLat - b.minLat) * 111;
  const dLng = (b.maxLng - b.minLng) * 111 * Math.cos(((b.minLat + b.maxLat) / 2) * (Math.PI / 180));
  return Math.hypot(dLat, dLng);
}

/** Environmental Intelligence: layer toggles, tap-to-score, and an hour slider. */
export default function MapExplorer({ govMode = false }) {
  const toast = useToast();
  const { position } = useGeolocation();
  const [hour, setHour] = useState(new Date().getHours());
  const [enabled, setEnabled] = useState({ risk: true, lights: true, incidents: true, zones: false, issues: true, facilities: true, reports: govMode });
  const [bounds, setBounds] = useState(null);
  const [area, setArea] = useState(null);
  const [heat, setHeat] = useState(null);
  const [loading, setLoading] = useState(false);
  const [tooFar, setTooFar] = useState(false);
  const [point, setPoint] = useState(null);
  const [pointScore, setPointScore] = useState(null);
  const [timeline, setTimeline] = useState(null);
  const [showLayers, setShowLayers] = useState(false);
  const reqId = useRef(0);

  const center = position || null;

  // layer data for the visible area
  useEffect(() => {
    if (!bounds) return undefined;
    if (diagonalKm(bounds) > 30) {
      setTooFar(true);
      return undefined;
    }
    setTooFar(false);
    const id = ++reqId.current;
    const t = setTimeout(async () => {
      setLoading(true);
      try {
        const [a, h] = await Promise.all([
          safetyApi.area(bounds, hour),
          enabled.risk ? safetyApi.heatmap(bounds, hour, 18) : Promise.resolve(null),
        ]);
        if (id !== reqId.current) return;
        setArea(a);
        setHeat(h);
      } catch (e) {
        if (id === reqId.current) toast.error(errorMessage(e, 'Could not load map layers'));
      } finally {
        if (id === reqId.current) setLoading(false);
      }
    }, 350);
    return () => clearTimeout(t);
  }, [bounds, hour, enabled.risk, toast]);

  // score for the tapped point
  const loadPoint = useCallback(
    async (p, h) => {
      setPointScore(null);
      try {
        const [s, t] = await Promise.all([safetyApi.score(p.lat, p.lng, h), safetyApi.timeline(p.lat, p.lng)]);
        setPointScore(s);
        setTimeline(t);
      } catch (e) {
        toast.error(errorMessage(e, 'Could not score this point'));
      }
    },
    [toast],
  );

  useEffect(() => {
    if (point) loadPoint(point, hour);
  }, [point, hour, loadPoint]);

  const cellSize = useMemo(() => {
    if (!heat || !bounds) return null;
    return { dLat: (bounds.maxLat - bounds.minLat) / 18, dLng: (bounds.maxLng - bounds.minLng) / 18 };
  }, [heat, bounds]);

  const upvote = async (r) => {
    try {
      const res = await reportApi.upvote(r.id);
      toast.success(res.upvoted ? 'Thanks — your "me too" raises its priority.' : 'Upvote removed.');
      setArea((a) => ({ ...a, reports: a.reports.map((x) => (x.id === r.id ? { ...x, upvoteCount: res.upvoteCount } : x)) }));
    } catch (e) {
      toast.error(errorMessage(e));
    }
  };

  const toggle = (k) => setEnabled((e) => ({ ...e, [k]: !e[k] }));
  const chartData = (timeline?.hours || []).map((h) => ({ ...h }));

  return (
    <div className="space-y-4">
      {!govMode && (
        <div>
          <h1 className="page-title">Map Explorer</h1>
          <p className="muted">Tap anywhere to see its Dynamic Safety Score and why. Slide the hour to see how risk changes.</p>
        </div>
      )}

      <div className="relative">
        <BaseMap center={center || { lat: 13.0827, lng: 80.2707 }} zoom={15} className={govMode ? 'h-[calc(100vh-11rem)] min-h-[480px] w-full' : 'h-[calc(100vh-15rem)] min-h-[460px] w-full'} onClick={setPoint} ariaLabel="Safety map">
          <InvalidateOnResize />
          <BoundsWatcher onChange={setBounds} />
          {center && <Recenter center={center} />}

          {enabled.risk && heat && cellSize &&
            heat.cells.map((c, i) => (
              <Rectangle
                key={`h${i}`}
                bounds={[[c.lat - cellSize.dLat / 2, c.lng - cellSize.dLng / 2], [c.lat + cellSize.dLat / 2, c.lng + cellSize.dLng / 2]]}
                pathOptions={{ stroke: false, fillColor: scoreColor(c.score), fillOpacity: c.score < 40 ? 0.32 : c.score < 70 ? 0.2 : 0.1 }}
                interactive={false}
              />
            ))}

          {enabled.zones && area?.zones.map((z) => (
            <Circle key={`z${z.id}`} center={[z.lat, z.lng]} radius={z.radiusM}
              pathOptions={{ color: z.isolated ? '#dc2626' : '#3d5f9c', weight: 1, dashArray: '4 6', fillColor: z.isolated ? '#dc2626' : '#3d5f9c', fillOpacity: z.isolated ? 0.12 : 0.05 }}>
              <Popup>
                <p className="font-semibold">{z.name}</p>
                <p className="text-xs">{z.areaType.toLowerCase()} area{z.nearMainRoad ? ' · main road' : ''}</p>
                <p className="text-xs">Activity at {hourLabel(hour)}: {z.activity}/100{z.isolated ? ' — isolated' : ''}</p>
              </Popup>
            </Circle>
          ))}

          {enabled.incidents && area?.incidents.map((i) => (
            <CircleMarker key={`i${i.id}`} center={[i.lat, i.lng]} radius={4 + i.severity * 1.6}
              pathOptions={{ stroke: false, fillColor: '#dc2626', fillOpacity: 0.18 + i.severity * 0.06 }}>
              <Popup>
                <p className="font-semibold">{i.type.replace(/_/g, ' ').toLowerCase()}</p>
                <p className="text-xs">Severity {i.severity}/5 · {new Date(i.occurredAt).toLocaleDateString()}</p>
              </Popup>
            </CircleMarker>
          ))}

          {area?.corridors.map((c) => (
            <Polyline key={`c${c.id}`} positions={[[c.startLat, c.startLng], [c.endLat, c.endLng]]}
              pathOptions={{ color: c.status === 'RESOLVED' ? '#16a34a' : '#dc2626', weight: 7, opacity: 0.45, dashArray: c.status === 'RESOLVED' ? null : '2 10', lineCap: 'round' }}>
              <Popup>
                <p className="font-semibold">{c.name}</p>
                <p className="text-xs">{c.status === 'RESOLVED' ? 'Resolved corridor' : 'High-risk corridor'} · night score {c.currentScore}</p>
              </Popup>
            </Polyline>
          ))}

          {enabled.lights && area?.streetlights.map((s) => (
            <CircleMarker key={`l${s.id}`} center={[s.lat, s.lng]} radius={s.status === 'FAULTY' ? 5 : 3.5}
              pathOptions={{ color: s.status === 'FAULTY' ? '#7f1d1d' : '#a16207', weight: 1, fillColor: s.status === 'FAULTY' ? '#1f2937' : '#facc15', fillOpacity: 0.95 }}>
              <Popup>Streetlight {s.status === 'FAULTY' ? 'faulty' : 'working'}</Popup>
            </CircleMarker>
          ))}

          {enabled.issues && area?.issues.filter((i) => i.status === 'OPEN').map((i) => (
            <Marker key={`x${i.id}`} position={[i.lat, i.lng]} icon={pinIcon('#d97706', '!', 24)}>
              <Popup>
                <p className="font-semibold">{i.type.replace(/_/g, ' ').toLowerCase()}</p>
                <p className="text-xs">{i.description}</p>
                <p className="text-xs">Severity {i.severity}/5</p>
              </Popup>
            </Marker>
          ))}

          {enabled.facilities && area?.facilities.map((f) => (
            <Marker key={`f${f.id}`} position={[f.lat, f.lng]} icon={pinIcon(FACILITY_COLOR[f.type], FACILITY_GLYPH[f.type], 28)}>
              <Popup>
                <p className="font-semibold">{f.name}</p>
                <p className="text-xs">{FACILITY_LABEL[f.type]}</p>
                {f.phone && <a className="text-xs font-semibold" href={`tel:${f.phone}`}>Call {f.phone}</a>}
              </Popup>
            </Marker>
          ))}

          {enabled.reports && area?.reports.map((r) => (
            <Marker key={`r${r.id}`} position={[r.lat, r.lng]} icon={pinIcon('#13a398', '•', 22)}>
              <Popup>
                <p className="font-semibold">{r.categoryLabel}</p>
                <p className="text-xs">{r.description}</p>
                <p className="text-xs">Status: {r.status.replace('_', ' ').toLowerCase()} · {r.upvoteCount} upvotes</p>
                {!govMode && (
                  <button type="button" onClick={() => upvote(r)} className="mt-1 rounded-lg bg-teal-600 px-2 py-1 text-xs font-semibold text-white">
                    Me too
                  </button>
                )}
              </Popup>
            </Marker>
          ))}

          {position && <Marker position={[position.lat, position.lng]} icon={meIcon()} />}
          {point && <Marker position={[point.lat, point.lng]} icon={pinIcon('#13203d', '?', 30)} />}
        </BaseMap>

        {/* layer toggles */}
        <div className="absolute left-3 top-3 z-[500] max-w-[calc(100%-1.5rem)]">
          <button type="button" onClick={() => setShowLayers((s) => !s)} className="inline-flex items-center gap-2 rounded-xl bg-white px-3 py-2 text-sm font-semibold text-navy-800 shadow-lift md:hidden" aria-expanded={showLayers}>
            <Layers className="h-4 w-4" aria-hidden="true" /> Layers
          </button>
          <div className={`${showLayers ? 'flex' : 'hidden'} mt-2 flex-wrap gap-1.5 rounded-2xl bg-white/95 p-2 shadow-lift md:mt-0 md:flex`} role="group" aria-label="Map layers">
            {LAYERS.map((l) => (
              <button key={l.key} type="button" onClick={() => toggle(l.key)} aria-pressed={enabled[l.key]}
                className={`chip ${enabled[l.key] ? 'border-navy-900 bg-navy-900 text-white' : 'border-navy-200 bg-white text-navy-700 hover:bg-navy-50'}`}>
                <l.icon className="h-3.5 w-3.5" aria-hidden="true" /> {l.label}
              </button>
            ))}
          </div>
        </div>

        {(loading || tooFar) && (
          <div className="absolute right-3 top-3 z-[500] inline-flex items-center gap-2 rounded-xl bg-white px-3 py-2 text-xs font-medium text-navy-700 shadow-lift">
            {tooFar ? 'Zoom in to load safety layers' : (<><Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" /> Updating</>)}
          </div>
        )}

        {/* hour slider */}
        <div className="absolute inset-x-3 bottom-3 z-[500] rounded-2xl bg-white/95 p-3 shadow-lift sm:left-auto sm:w-80">
          <label htmlFor="hour" className="flex items-center justify-between text-xs font-semibold text-navy-700">
            <span>Time of day</span>
            <span className="rounded-full bg-navy-900 px-2 py-0.5 text-white">{hourLabel(hour)}</span>
          </label>
          <input id="hour" type="range" min="0" max="23" step="1" value={hour} onChange={(e) => setHour(Number(e.target.value))} className="mt-2 w-full" aria-valuetext={hourLabel(hour)} />
          <div className="flex justify-between text-[10px] text-navy-400">
            <span>12 AM</span><span>6 AM</span><span>12 PM</span><span>6 PM</span><span>11 PM</span>
          </div>
        </div>

        {/* point panel */}
        {point && (
          <div className="absolute inset-x-3 bottom-28 z-[600] max-h-[60%] overflow-y-auto rounded-2xl bg-white p-4 shadow-lift sm:bottom-3 sm:left-3 sm:right-auto sm:max-h-[calc(100%-5rem)] sm:w-96 sm:top-16" role="dialog" aria-label="Safety score for selected point">
            <div className="flex items-start justify-between gap-2">
              <div>
                <p className="text-xs font-semibold uppercase tracking-wider text-navy-400">Selected point</p>
                <p className="text-sm font-semibold text-navy-900">{pointScore?.areaName || `${point.lat.toFixed(4)}, ${point.lng.toFixed(4)}`} · {hourLabel(hour)}</p>
              </div>
              <button type="button" onClick={() => { setPoint(null); setPointScore(null); }} className="rounded-lg p-1 text-navy-400 hover:bg-navy-50" aria-label="Close">
                <X className="h-4 w-4" />
              </button>
            </div>
            {!pointScore ? (
              <div className="mt-3 space-y-2"><Skeleton className="mx-auto h-20 w-40" /><Skeleton className="h-4" /><Skeleton className="h-4 w-2/3" /></div>
            ) : (
              <>
                <div className="mt-2 flex items-center gap-3">
                  <ScoreGauge score={pointScore.score} size={120} />
                  <p className={`text-sm font-semibold ${bandOf(pointScore.score).text}`}>{pointScore.headline}</p>
                </div>
                {chartData.length > 0 && (
                  <div className="mt-2 h-24">
                    <ResponsiveContainer width="100%" height="100%">
                      <BarChart data={chartData} margin={{ top: 4, right: 0, left: 0, bottom: 0 }}>
                        <XAxis dataKey="hour" tickFormatter={(h) => (h % 6 === 0 ? hourLabel(h) : '')} tick={{ fontSize: 9, fill: '#5f80b8' }} axisLine={false} tickLine={false} interval={0} />
                        <Tooltip formatter={(v) => [v, 'Score']} labelFormatter={(h) => hourLabel(h)} />
                        <ReferenceLine x={hour} stroke="#13203d" strokeDasharray="3 3" />
                        <Bar dataKey="score" radius={[3, 3, 0, 0]} onClick={(d) => setHour(d.hour)}>
                          {chartData.map((d) => <Cell key={d.hour} fill={scoreColor(d.score)} fillOpacity={d.hour === hour ? 1 : 0.6} cursor="pointer" />)}
                        </Bar>
                      </BarChart>
                    </ResponsiveContainer>
                  </div>
                )}
                <div className="mt-3"><FactorList factors={pointScore.factors} limit={5} /></div>
              </>
            )}
          </div>
        )}
      </div>

      <div className="flex flex-wrap gap-x-4 gap-y-1 text-xs text-navy-500">
        <span className="inline-flex items-center gap-1.5"><span className="h-2.5 w-2.5 rounded-full bg-yellow-400 ring-1 ring-yellow-700" /> Working light</span>
        <span className="inline-flex items-center gap-1.5"><span className="h-2.5 w-2.5 rounded-full bg-gray-800 ring-1 ring-red-900" /> Faulty light</span>
        <span className="inline-flex items-center gap-1.5"><span className="h-2.5 w-2.5 rounded-full bg-danger-500/50" /> Past incident</span>
        <span className="inline-flex items-center gap-1.5"><MapPin className="h-3 w-3 text-caution-600" aria-hidden="true" /> Infrastructure issue</span>
        <span className="inline-flex items-center gap-1.5"><span className="h-1.5 w-5 rounded bg-danger-500/60" /> High-risk corridor</span>
      </div>
    </div>
  );
}
