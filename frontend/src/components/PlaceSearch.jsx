import { useEffect, useId, useRef, useState } from 'react';
import { Crosshair, Loader2, MapPin, Search, X } from 'lucide-react';
import { searchPlaces } from '../api/services.js';
import { useDebounce } from '../hooks/useDebounce.js';
import { getCurrentPosition } from '../hooks/useGeolocation.js';
import { DEMO_CENTER } from '../utils/constants.js';

/**
 * Address search (OpenStreetMap Nominatim, debounced) with a "use my location" button.
 * value / onChange: { lat, lng, label } | null
 */
export default function PlaceSearch({ label, value, onChange, placeholder = 'Search a place or address', allowMyLocation = true, near, error, id: idProp }) {
  const autoId = useId();
  const id = idProp || autoId;
  const [query, setQuery] = useState(value?.label || '');
  const [results, setResults] = useState([]);
  const [open, setOpen] = useState(false);
  const [loading, setLoading] = useState(false);
  const [locating, setLocating] = useState(false);
  const [searchError, setSearchError] = useState('');
  const [active, setActive] = useState(-1);
  const debounced = useDebounce(query, 450);
  const skipNext = useRef(false);
  const boxRef = useRef(null);

  useEffect(() => {
    if (value?.label && value.label !== query) {
      skipNext.current = true;
      setQuery(value.label);
    }
    if (!value) setQuery((q) => q);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [value?.label]);

  useEffect(() => {
    if (skipNext.current) {
      skipNext.current = false;
      return undefined;
    }
    if (debounced.trim().length < 3) {
      setResults([]);
      return undefined;
    }
    const ctrl = new AbortController();
    setLoading(true);
    setSearchError('');
    searchPlaces(debounced.trim(), near || DEMO_CENTER, ctrl.signal)
      .then((r) => {
        setResults(r);
        setOpen(true);
        setActive(-1);
      })
      .catch((e) => {
        if (e.name !== 'AbortError') setSearchError('Address search is unavailable. Tap the map or use your location.');
      })
      .finally(() => setLoading(false));
    return () => ctrl.abort();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [debounced]);

  useEffect(() => {
    const onDoc = (e) => {
      if (boxRef.current && !boxRef.current.contains(e.target)) setOpen(false);
    };
    document.addEventListener('mousedown', onDoc);
    return () => document.removeEventListener('mousedown', onDoc);
  }, []);

  const pick = (r) => {
    skipNext.current = true;
    setQuery(r.short || r.label);
    setOpen(false);
    setResults([]);
    onChange({ lat: r.lat, lng: r.lng, label: r.short || r.label });
  };

  const useMine = async () => {
    setLocating(true);
    const pos = await getCurrentPosition(8000);
    setLocating(false);
    skipNext.current = true;
    if (pos) {
      setQuery('My location');
      onChange({ lat: pos.lat, lng: pos.lng, label: 'My location' });
    } else {
      setQuery(DEMO_CENTER.label);
      onChange({ lat: DEMO_CENTER.lat, lng: DEMO_CENTER.lng, label: DEMO_CENTER.label });
      setSearchError('Location permission is unavailable, so the demo location was used.');
    }
  };

  const onKeyDown = (e) => {
    if (!open || results.length === 0) return;
    if (e.key === 'ArrowDown') {
      e.preventDefault();
      setActive((a) => Math.min(results.length - 1, a + 1));
    } else if (e.key === 'ArrowUp') {
      e.preventDefault();
      setActive((a) => Math.max(0, a - 1));
    } else if (e.key === 'Enter' && active >= 0) {
      e.preventDefault();
      pick(results[active]);
    } else if (e.key === 'Escape') setOpen(false);
  };

  return (
    <div ref={boxRef} className="relative">
      {label && (
        <label htmlFor={id} className="label">
          {label}
        </label>
      )}
      <div className="flex gap-2">
        <div className="relative flex-1">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-navy-400" aria-hidden="true" />
          <input
            id={id}
            value={query}
            onChange={(e) => {
              setQuery(e.target.value);
              if (!e.target.value) onChange(null);
            }}
            onFocus={() => results.length && setOpen(true)}
            onKeyDown={onKeyDown}
            placeholder={placeholder}
            className={`input pl-9 pr-9 ${error ? 'input-error' : ''}`}
            autoComplete="off"
            role="combobox"
            aria-expanded={open}
            aria-controls={`${id}-list`}
            aria-autocomplete="list"
            aria-invalid={error ? 'true' : undefined}
          />
          {loading ? (
            <Loader2 className="absolute right-3 top-1/2 h-4 w-4 -translate-y-1/2 animate-spin text-navy-400" aria-hidden="true" />
          ) : query ? (
            <button
              type="button"
              onClick={() => {
                setQuery('');
                setResults([]);
                onChange(null);
              }}
              className="absolute right-2 top-1/2 -translate-y-1/2 rounded-md p-1 text-navy-400 hover:text-navy-700"
              aria-label="Clear"
            >
              <X className="h-4 w-4" />
            </button>
          ) : null}
        </div>
        {allowMyLocation && (
          <button
            type="button"
            onClick={useMine}
            className="inline-flex h-[42px] w-[42px] shrink-0 items-center justify-center rounded-xl border border-navy-200 bg-white text-teal-700 hover:bg-teal-50"
            aria-label="Use my location"
            title="Use my location"
          >
            {locating ? <Loader2 className="h-4 w-4 animate-spin" /> : <Crosshair className="h-4 w-4" />}
          </button>
        )}
      </div>
      {open && results.length > 0 && (
        <ul id={`${id}-list`} role="listbox" className="absolute z-[1100] mt-1 max-h-72 w-full overflow-auto rounded-xl border border-navy-100 bg-white py-1 shadow-lift">
          {results.map((r, i) => (
            <li key={`${r.lat},${r.lng},${i}`} role="option" aria-selected={i === active}>
              <button
                type="button"
                onClick={() => pick(r)}
                className={`flex w-full items-start gap-2 px-3 py-2 text-left text-sm hover:bg-navy-50 ${i === active ? 'bg-navy-50' : ''}`}
              >
                <MapPin className="mt-0.5 h-4 w-4 shrink-0 text-teal-600" aria-hidden="true" />
                <span className="min-w-0">
                  <span className="block font-medium text-navy-900">{r.short}</span>
                  <span className="block truncate text-xs text-navy-500">{r.label}</span>
                </span>
              </button>
            </li>
          ))}
        </ul>
      )}
      {(error || searchError) && <p className={`mt-1 text-xs font-medium ${error ? 'text-danger-600' : 'text-caution-700'}`}>{error || searchError}</p>}
    </div>
  );
}
