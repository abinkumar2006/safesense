import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { CircleMarker, Marker, Polyline, Popup } from 'react-leaflet';
import { AlertOctagon, Clock, Flag, MapPin, Phone, Radio } from 'lucide-react';
import BaseMap, { FitBounds, meIcon, pinIcon } from '../../components/map/BaseMap.jsx';
import Logo from '../../components/ui/Logo.jsx';
import Badge from '../../components/ui/Badge.jsx';
import { Spinner } from '../../components/ui/Feedback.jsx';
import { shareApi } from '../../api/services.js';
import { errorMessage } from '../../api/client.js';
import { useInterval } from '../../hooks/useDebounce.js';
import { formatTime, timeAgo } from '../../utils/format.js';
import { DEMO_CENTER } from '../../utils/constants.js';

/** Public live-tracking page for /track/:token (no login), polling every 4 seconds. */
export default function TrackPublic() {
  const { token } = useParams();
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [fitKey, setFitKey] = useState(0);

  const load = useCallback(async () => {
    try {
      const d = await shareApi.publicView(token);
      setData((prev) => {
        if (!prev || prev.lastLat == null) setFitKey((k) => k + 1);
        return d;
      });
      setError('');
    } catch (e) {
      setError(e.response?.status === 404 ? 'This tracking link is invalid or has been removed.' : errorMessage(e));
    } finally {
      setLoading(false);
    }
  }, [token]);

  useEffect(() => {
    load();
  }, [load]);
  useInterval(load, data && !data.active ? null : 4000);

  const pos = data?.lastLat != null ? [data.lastLat, data.lastLng] : null;
  const trail = data?.trail || [];
  const fitPoints = pos ? [pos, ...(data?.destLat != null ? [[data.destLat, data.destLng]] : [])] : [];

  return (
    <div className="flex min-h-screen flex-col bg-surface">
      <header className="flex items-center justify-between border-b border-navy-100 bg-white px-4 py-3">
        <Link to="/welcome" aria-label="SAFE SENSE">
          <Logo />
        </Link>
        {data && (
          data.active ? (
            <Badge tone={data.sosActive ? 'danger' : 'success'} icon={Radio}>
              {data.sosActive ? 'SOS · live' : 'Live'}
            </Badge>
          ) : (
            <Badge tone="neutral">{data.expired ? 'Link expired' : 'Sharing ended'}</Badge>
          )
        )}
      </header>

      {loading ? (
        <div className="flex flex-1 items-center justify-center">
          <Spinner label="Loading live location…" />
        </div>
      ) : error ? (
        <div className="mx-auto mt-16 max-w-md px-6 text-center">
          <MapPin className="mx-auto h-10 w-10 text-navy-300" aria-hidden="true" />
          <h1 className="mt-3 text-lg font-semibold text-navy-900">Tracking unavailable</h1>
          <p className="mt-1 text-sm text-navy-500">{error}</p>
        </div>
      ) : (
        <div className="mx-auto flex w-full max-w-5xl flex-1 flex-col gap-4 p-4 lg:flex-row">
          <div className="flex-1">
            <BaseMap center={pos ? { lat: pos[0], lng: pos[1] } : DEMO_CENTER} zoom={16} className="h-[60vh] w-full lg:h-[calc(100vh-7rem)]" ariaLabel="Live location map">
              {trail.length > 1 && <Polyline positions={trail} pathOptions={{ color: '#13a398', weight: 4, opacity: 0.7 }} />}
              {data.destLat != null && (
                <Marker position={[data.destLat, data.destLng]} icon={pinIcon('#13203d', '⚑')}>
                  <Popup>Destination: {data.destinationName}</Popup>
                </Marker>
              )}
              {pos && (
                <>
                  {data.sosActive && <CircleMarker center={pos} radius={28} pathOptions={{ color: '#dc2626', fillColor: '#dc2626', fillOpacity: 0.15, weight: 1 }} />}
                  <Marker position={pos} icon={meIcon()}>
                    <Popup>{data.name} · updated {timeAgo(data.lastUpdateAt)}</Popup>
                  </Marker>
                </>
              )}
              <FitBounds key={fitKey} points={fitPoints} />
            </BaseMap>
          </div>
          <aside className="w-full space-y-3 lg:w-80">
            {data.sosActive && (
              <div className="rounded-2xl bg-danger-600 p-4 text-white shadow-sos" role="alert">
                <p className="flex items-center gap-2 font-semibold">
                  <AlertOctagon className="h-5 w-5" aria-hidden="true" /> {data.name} triggered an SOS
                </p>
                <p className="mt-1 text-sm text-white/85">
                  {data.sosTrigger === 'SLEEP_NO_RESPONSE' && 'No answer to a Sleep Protection check-in. '}
                  {data.sosTrigger === 'ROUTE_DEVIATION' && 'Their journey left the expected route. '}
                  {data.sosTrigger === 'VOICE' && 'Triggered by their safe word. '}
                  Since {formatTime(data.sosCreatedAt)}. Try calling them; if you can't reach them, call 112.
                </p>
                <a href="tel:112" className="mt-3 inline-flex items-center gap-2 rounded-xl bg-white px-3 py-2 text-sm font-semibold text-danger-700">
                  <Phone className="h-4 w-4" aria-hidden="true" /> Call 112
                </a>
              </div>
            )}
            <div className="rounded-2xl border border-navy-100 bg-white p-4 shadow-card">
              <p className="text-xs font-semibold uppercase tracking-wider text-navy-400">Following</p>
              <p className="mt-1 text-lg font-semibold text-navy-900">{data.name}</p>
              <dl className="mt-3 space-y-2 text-sm">
                <div className="flex items-center gap-2 text-navy-600">
                  <Clock className="h-4 w-4 text-navy-400" aria-hidden="true" />
                  <dt className="sr-only">Last update</dt>
                  <dd>{data.lastUpdateAt ? `Updated ${timeAgo(data.lastUpdateAt)}` : 'Waiting for the first location…'}</dd>
                </div>
                {data.destinationName && (
                  <div className="flex items-center gap-2 text-navy-600">
                    <Flag className="h-4 w-4 text-navy-400" aria-hidden="true" />
                    <dt className="sr-only">Destination</dt>
                    <dd>Heading to {data.destinationName}</dd>
                  </div>
                )}
                <div className="flex items-center gap-2 text-navy-600">
                  <Radio className="h-4 w-4 text-navy-400" aria-hidden="true" />
                  <dt className="sr-only">Link expiry</dt>
                  <dd>{data.active ? `Link active until ${formatTime(data.expiresAt)}` : 'This share has ended'}</dd>
                </div>
              </dl>
              {pos && (
                <a
                  href={`https://www.openstreetmap.org/?mlat=${pos[0]}&mlon=${pos[1]}#map=17/${pos[0]}/${pos[1]}`}
                  target="_blank"
                  rel="noreferrer"
                  className="mt-4 inline-flex text-sm font-semibold text-teal-700 hover:underline"
                >
                  Open in OpenStreetMap
                </a>
              )}
            </div>
            <p className="px-1 text-xs text-navy-400">Location refreshes every few seconds while sharing is active. Shared via SAFE SENSE.</p>
          </aside>
        </div>
      )}
    </div>
  );
}
