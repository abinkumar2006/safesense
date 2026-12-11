import { useCallback, useEffect, useRef, useState } from 'react';
import { DEMO_CENTER } from '../utils/constants.js';

/**
 * One-shot position with graceful fallback to the demo centre when GPS is denied or unavailable.
 * status: 'idle' | 'locating' | 'ok' | 'denied' | 'unavailable'
 */
export function useGeolocation({ auto = true } = {}) {
  const [position, setPosition] = useState(null);
  const [status, setStatus] = useState('idle');
  const [usingFallback, setUsingFallback] = useState(false);
  const mounted = useRef(true);

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);

  const applyDemo = useCallback(() => {
    setPosition({ lat: DEMO_CENTER.lat, lng: DEMO_CENTER.lng, accuracy: null });
    setUsingFallback(true);
  }, []);

  const locate = useCallback(() => {
    if (!('geolocation' in navigator)) {
      setStatus('unavailable');
      applyDemo();
      return Promise.resolve(null);
    }
    setStatus('locating');
    return new Promise((resolve) => {
      navigator.geolocation.getCurrentPosition(
        (pos) => {
          if (!mounted.current) return resolve(null);
          const p = { lat: pos.coords.latitude, lng: pos.coords.longitude, accuracy: pos.coords.accuracy };
          setPosition(p);
          setUsingFallback(false);
          setStatus('ok');
          resolve(p);
        },
        (err) => {
          if (!mounted.current) return resolve(null);
          setStatus(err.code === 1 ? 'denied' : 'unavailable');
          applyDemo();
          resolve(null);
        },
        { enableHighAccuracy: true, timeout: 8000, maximumAge: 30000 },
      );
    });
  }, [applyDemo]);

  useEffect(() => {
    if (auto) locate();
  }, [auto, locate]);

  return { position, status, usingFallback, locate, applyDemo, setPosition };
}

/** Promise-based single location read used by SOS and sharing (resolves null on failure). */
export function getCurrentPosition(timeout = 8000) {
  return new Promise((resolve) => {
    if (!('geolocation' in navigator)) return resolve(null);
    navigator.geolocation.getCurrentPosition(
      (pos) => resolve({ lat: pos.coords.latitude, lng: pos.coords.longitude, accuracy: pos.coords.accuracy }),
      () => resolve(null),
      { enableHighAccuracy: true, timeout, maximumAge: 15000 },
    );
  });
}
