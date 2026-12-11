import { useEffect } from 'react';
import { MapContainer, TileLayer, useMap, useMapEvents } from 'react-leaflet';
import L from 'leaflet';

/** OpenStreetMap base map (no API key). */
export default function BaseMap({ center, zoom = 15, className = 'h-72 w-full', children, onClick, scrollWheelZoom = true, ariaLabel = 'Map' }) {
  return (
    <div className={`relative overflow-hidden rounded-2xl ${className}`} role="region" aria-label={ariaLabel}>
      <MapContainer center={[center.lat, center.lng]} zoom={zoom} scrollWheelZoom={scrollWheelZoom} className="h-full w-full" attributionControl>
        <TileLayer
          attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
          url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
          maxZoom={19}
        />
        {onClick && <ClickHandler onClick={onClick} />}
        {children}
      </MapContainer>
    </div>
  );
}

export function ClickHandler({ onClick }) {
  useMapEvents({
    click: (e) => onClick({ lat: e.latlng.lat, lng: e.latlng.lng }),
  });
  return null;
}

/** Re-centres the map when the given centre changes. */
export function Recenter({ center, zoom }) {
  const map = useMap();
  useEffect(() => {
    if (center) map.setView([center.lat, center.lng], zoom ?? map.getZoom(), { animate: true });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [center?.lat, center?.lng, zoom]);
  return null;
}

/** Fits the view to a set of [lat, lng] points. */
export function FitBounds({ points, padding = 40, maxZoom = 16 }) {
  const map = useMap();
  const key = points && points.length ? `${points.length}:${points[0]}:${points[points.length - 1]}` : '';
  useEffect(() => {
    if (!points || points.length === 0) return;
    if (points.length === 1) {
      map.setView(points[0], Math.min(maxZoom, 16));
      return;
    }
    map.fitBounds(L.latLngBounds(points), { padding: [padding, padding], maxZoom });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key]);
  return null;
}

/** Reports the visible bounds on load and after every pan/zoom. */
export function BoundsWatcher({ onChange }) {
  const map = useMapEvents({
    moveend: () => onChange(boundsOf(map)),
  });
  useEffect(() => {
    onChange(boundsOf(map));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  return null;
}

/** Fixes grey tiles when a map is mounted inside a container that changes size. */
export function InvalidateOnResize() {
  const map = useMap();
  useEffect(() => {
    const t = setTimeout(() => map.invalidateSize(), 150);
    const onResize = () => map.invalidateSize();
    window.addEventListener('resize', onResize);
    return () => {
      clearTimeout(t);
      window.removeEventListener('resize', onResize);
    };
  }, [map]);
  return null;
}

export function boundsOf(map) {
  const b = map.getBounds();
  return {
    minLat: +b.getSouth().toFixed(6),
    minLng: +b.getWest().toFixed(6),
    maxLat: +b.getNorth().toFixed(6),
    maxLng: +b.getEast().toFixed(6),
  };
}

const iconCache = new Map();

/** Small coloured map pin built from HTML (no image assets needed). */
export function pinIcon(color = '#13a398', glyph = '', size = 30) {
  const key = `${color}|${glyph}|${size}`;
  if (iconCache.has(key)) return iconCache.get(key);
  const icon = L.divIcon({
    className: 'ss-pin',
    html: `<div style="width:${size}px;height:${size}px;border-radius:50% 50% 50% 0;transform:rotate(-45deg);background:${color};border:2px solid #fff;box-shadow:0 2px 6px rgba(0,0,0,.35);display:flex;align-items:center;justify-content:center"><span style="transform:rotate(45deg);color:#fff;font:700 ${Math.round(size * 0.42)}px Inter,sans-serif">${glyph}</span></div>`,
    iconSize: [size, size],
    iconAnchor: [size / 2, size],
    popupAnchor: [0, -size],
  });
  iconCache.set(key, icon);
  return icon;
}

/** Pulsing "you are here" dot. */
export function meIcon() {
  return L.divIcon({
    className: 'ss-pin',
    html: '<div style="position:relative;width:20px;height:20px"><span style="position:absolute;inset:-8px;border-radius:9999px;background:rgba(19,163,152,.25)"></span><span style="position:absolute;inset:0;border-radius:9999px;background:#13a398;border:3px solid #fff;box-shadow:0 1px 4px rgba(0,0,0,.4)"></span></div>',
    iconSize: [20, 20],
    iconAnchor: [10, 10],
  });
}
