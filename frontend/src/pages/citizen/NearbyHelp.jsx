import { useCallback, useEffect, useState } from 'react';
import { Marker, Popup } from 'react-leaflet';
import { Ambulance, Flame, Navigation, Phone, ShieldAlert, Siren } from 'lucide-react';
import Card from '../../components/ui/Card.jsx';
import BaseMap, { FitBounds, InvalidateOnResize, meIcon, pinIcon } from '../../components/map/BaseMap.jsx';
import { EmptyState, ErrorBanner, SkeletonCard } from '../../components/ui/Feedback.jsx';
import { facilityApi } from '../../api/services.js';
import { errorMessage } from '../../api/client.js';
import { useGeolocation } from '../../hooks/useGeolocation.js';
import { FACILITY_LABEL } from '../../utils/constants.js';
import { formatDistance } from '../../utils/format.js';

const TYPES = [
  { v: 'ALL', l: 'All', icon: Siren },
  { v: 'POLICE', l: 'Police', icon: ShieldAlert },
  { v: 'HOSPITAL', l: 'Hospitals', icon: Ambulance },
  { v: 'FIRE', l: 'Fire', icon: Flame },
];
const COLOR = { POLICE: '#233b69', HOSPITAL: '#0c837b', FIRE: '#b45309' };
const GLYPH = { POLICE: 'P', HOSPITAL: '+', FIRE: 'F' };
const ICON = { POLICE: ShieldAlert, HOSPITAL: Ambulance, FIRE: Flame };

export default function NearbyHelp() {
  const { position, usingFallback } = useGeolocation();
  const [type, setType] = useState('ALL');
  const [list, setList] = useState(null);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    if (!position) return;
    setList(null);
    setError('');
    try {
      setList(await facilityApi.nearby(position.lat, position.lng, type, 15));
    } catch (e) {
      setError(errorMessage(e, 'Could not load nearby facilities'));
    }
  }, [position, type]);

  useEffect(() => {
    load();
  }, [load]);

  return (
    <div className="space-y-5">
      <div>
        <h1 className="page-title">Nearby help</h1>
        <p className="muted">Closest police stations, hospitals and fire stations{usingFallback ? ' (from the demo location)' : ''}.</p>
      </div>

      <div className="grid grid-cols-3 gap-2">
        <a href="tel:112" className="flex flex-col items-center gap-1 rounded-2xl bg-danger-600 p-3 text-white shadow-sos">
          <Siren className="h-5 w-5" aria-hidden="true" /><span className="text-sm font-bold">112</span><span className="text-[11px] text-white/80">Emergency</span>
        </a>
        <a href="tel:100" className="flex flex-col items-center gap-1 rounded-2xl bg-navy-900 p-3 text-white">
          <ShieldAlert className="h-5 w-5" aria-hidden="true" /><span className="text-sm font-bold">100</span><span className="text-[11px] text-white/80">Police</span>
        </a>
        <a href="tel:1091" className="flex flex-col items-center gap-1 rounded-2xl bg-teal-700 p-3 text-white">
          <Phone className="h-5 w-5" aria-hidden="true" /><span className="text-sm font-bold">1091</span><span className="text-[11px] text-white/80">Women helpline</span>
        </a>
      </div>

      <div className="flex flex-wrap gap-2" role="group" aria-label="Facility type">
        {TYPES.map((t) => (
          <button key={t.v} type="button" onClick={() => setType(t.v)} aria-pressed={type === t.v}
            className={`chip ${type === t.v ? 'border-navy-900 bg-navy-900 text-white' : 'border-navy-200 bg-white text-navy-700 hover:bg-navy-50'}`}>
            <t.icon className="h-3.5 w-3.5" aria-hidden="true" /> {t.l}
          </button>
        ))}
      </div>

      <ErrorBanner message={error} onRetry={load} />

      <div className="grid gap-5 lg:grid-cols-[1fr_1.1fr]">
        <div className="min-w-0 space-y-3">
          {!list && !error && [0, 1, 2].map((i) => <SkeletonCard key={i} lines={2} />)}
          {list && list.length === 0 && <EmptyState icon={Siren} title="No facilities found nearby" message="Try another type, or call 112." />}
          {list?.map((f) => {
            const Icon = ICON[f.type];
            return (
              <Card key={f.id} className="flex items-center gap-3">
                <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl text-white" style={{ backgroundColor: COLOR[f.type] }}>
                  <Icon className="h-5 w-5" aria-hidden="true" />
                </span>
                <div className="min-w-0 flex-1">
                  <p className="truncate font-semibold text-navy-900">{f.name}</p>
                  <p className="text-xs text-navy-500">{FACILITY_LABEL[f.type]} · {formatDistance(f.distanceM)}{f.open24h ? ' · 24×7' : ''}</p>
                </div>
                <a href={`https://www.openstreetmap.org/directions?route=${position.lat}%2C${position.lng}%3B${f.lat}%2C${f.lng}`} target="_blank" rel="noreferrer"
                  className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-xl border border-navy-200 text-navy-700 hover:bg-navy-50" aria-label={`Directions to ${f.name}`}>
                  <Navigation className="h-4 w-4" />
                </a>
                {f.phone && (
                  <a href={`tel:${f.phone}`} className="inline-flex h-10 shrink-0 items-center gap-1.5 rounded-xl bg-teal-600 px-3 text-sm font-semibold text-white hover:bg-teal-700" aria-label={`Call ${f.name} on ${f.phone}`}>
                    <Phone className="h-4 w-4" aria-hidden="true" /> <span className="hidden sm:inline">{f.phone}</span>
                  </a>
                )}
              </Card>
            );
          })}
        </div>
        <div className="min-w-0 lg:sticky lg:top-20 lg:self-start">
          {position && (
            <BaseMap center={position} zoom={14} className="h-[360px] w-full lg:h-[520px]" ariaLabel="Facilities map">
              <InvalidateOnResize />
              <Marker position={[position.lat, position.lng]} icon={meIcon()} />
              {list?.map((f) => (
                <Marker key={f.id} position={[f.lat, f.lng]} icon={pinIcon(COLOR[f.type], GLYPH[f.type])}>
                  <Popup>
                    <p className="font-semibold">{f.name}</p>
                    <p className="text-xs">{formatDistance(f.distanceM)} away</p>
                  </Popup>
                </Marker>
              ))}
              {list && list.length > 0 && <FitBounds points={[[position.lat, position.lng], ...list.slice(0, 6).map((f) => [f.lat, f.lng])]} />}
            </BaseMap>
          )}
        </div>
      </div>
    </div>
  );
}
