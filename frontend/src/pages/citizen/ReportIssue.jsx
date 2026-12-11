import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Marker } from 'react-leaflet';
import { Camera, Crosshair, ImagePlus, Send, ThumbsUp, Trash2 } from 'lucide-react';
import Card, { CardHeader } from '../../components/ui/Card.jsx';
import Button from '../../components/ui/Button.jsx';
import Field from '../../components/ui/Field.jsx';
import BaseMap, { InvalidateOnResize, Recenter, pinIcon } from '../../components/map/BaseMap.jsx';
import { useGeolocation } from '../../hooks/useGeolocation.js';
import { useDebounce } from '../../hooks/useDebounce.js';
import { useToast } from '../../context/ToastContext.jsx';
import { reportApi } from '../../api/services.js';
import { errorMessage, fieldErrors } from '../../api/client.js';
import { CATEGORIES, MAX_PHOTO_BYTES, PHOTO_TYPES } from '../../utils/constants.js';
import { formatDistance } from '../../utils/format.js';

export default function ReportIssue() {
  const navigate = useNavigate();
  const toast = useToast();
  const { position, usingFallback, locate, status } = useGeolocation();
  const [category, setCategory] = useState('');
  const [description, setDescription] = useState('');
  const [pin, setPin] = useState(null);
  const [photo, setPhoto] = useState(null);
  const [preview, setPreview] = useState('');
  const [errors, setErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const [similar, setSimilar] = useState([]);
  const fileRef = useRef(null);
  const debouncedPin = useDebounce(pin, 500);

  useEffect(() => {
    if (position && !pin) setPin({ lat: position.lat, lng: position.lng });
  }, [position, pin]);

  useEffect(() => () => preview && URL.revokeObjectURL(preview), [preview]);

  // duplicates nearby: suggest a "me too" instead of a new report
  useEffect(() => {
    if (!debouncedPin || !category) {
      setSimilar([]);
      return;
    }
    reportApi
      .list({ lat: debouncedPin.lat, lng: debouncedPin.lng, radiusM: 150, category, status: 'OPEN', size: 3 })
      .then((r) => setSimilar(r.content.filter((x) => !x.mine)))
      .catch(() => setSimilar([]));
  }, [debouncedPin, category]);

  const pickPhoto = (e) => {
    const f = e.target.files?.[0];
    e.target.value = '';
    if (!f) return;
    if (!PHOTO_TYPES.includes(f.type)) {
      setErrors((x) => ({ ...x, photo: 'Use a JPEG, PNG or WebP image' }));
      return;
    }
    if (f.size > MAX_PHOTO_BYTES) {
      setErrors((x) => ({ ...x, photo: 'Photo must be 5 MB or smaller' }));
      return;
    }
    setErrors((x) => ({ ...x, photo: undefined }));
    setPhoto(f);
    setPreview(URL.createObjectURL(f));
  };

  const upvote = async (r) => {
    try {
      const res = await reportApi.upvote(r.id);
      setSimilar((list) => list.map((x) => (x.id === r.id ? { ...x, upvotedByMe: res.upvoted, upvoteCount: res.upvoteCount } : x)));
      toast.success(res.upvoted ? 'Added your "me too" — this raises its priority.' : 'Upvote removed.');
    } catch (e) {
      toast.error(errorMessage(e));
    }
  };

  const submit = async (e) => {
    e.preventDefault();
    const errs = {};
    if (!category) errs.category = 'Choose what you are reporting';
    if (description.trim().length < 10) errs.description = 'Describe the issue in at least 10 characters';
    if (!pin) errs.location = 'Set the location on the map';
    setErrors(errs);
    if (Object.keys(errs).length) return;
    setSubmitting(true);
    try {
      const created = await reportApi.create({ category, description: description.trim(), lat: pin.lat, lng: pin.lng });
      if (photo) {
        try {
          await reportApi.uploadPhoto(created.id, photo);
        } catch (err) {
          toast.warning(`Report saved, but the photo failed: ${errorMessage(err)}`);
        }
      }
      toast.success('Report submitted. You can track it in My Reports.');
      navigate(`/app/reports?focus=${created.id}`);
    } catch (err) {
      toast.error(errorMessage(err, 'Could not submit the report'));
      setErrors(fieldErrors(err));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <form onSubmit={submit} className="space-y-5" noValidate>
      <div>
        <h1 className="page-title">Report an issue</h1>
        <p className="muted">Faulty lights, damaged roads and unsafe spots go straight to the authority queue.</p>
      </div>

      <Card>
        <CardHeader title="What are you reporting?" />
        <div className="grid grid-cols-2 gap-2 sm:grid-cols-3" role="radiogroup" aria-label="Category" aria-invalid={errors.category ? 'true' : undefined}>
          {CATEGORIES.map((c) => (
            <button key={c.value} type="button" role="radio" aria-checked={category === c.value} onClick={() => setCategory(c.value)}
              className={`flex items-center gap-2 rounded-xl border p-3 text-left text-sm font-medium transition ${category === c.value ? 'border-teal-500 bg-teal-50 text-teal-900' : 'border-navy-200 text-navy-700 hover:bg-navy-50'}`}>
              <c.icon className={`h-5 w-5 shrink-0 ${category === c.value ? 'text-teal-600' : 'text-navy-400'}`} aria-hidden="true" />
              {c.label}
            </button>
          ))}
        </div>
        {errors.category && <p className="mt-2 text-xs font-medium text-danger-600">{errors.category}</p>}

        <Field as="textarea" label="Description" className="mt-4" value={description} onChange={(e) => setDescription(e.target.value)} maxLength={2000}
          placeholder="What's wrong, and when is it a problem? e.g. 'Three lights out near the bus stop, very dark after 8 pm.'"
          error={errors.description} hint={`${description.length}/2000`} required />
      </Card>

      <Card>
        <CardHeader title="Where is it?" subtitle="We used your location. Tap the map to move the pin." action={
          <Button variant="secondary" size="sm" icon={Crosshair} onClick={async () => { const p = await locate(); if (p) setPin(p); }}>
            My location
          </Button>
        } />
        {usingFallback && (
          <p className="mb-3 rounded-xl bg-caution-50 px-3 py-2 text-xs text-caution-700">
            {status === 'denied' ? 'Location permission is blocked' : 'Location unavailable'} — the pin starts at the demo location. Tap the map to place it.
          </p>
        )}
        <BaseMap center={pin || { lat: 13.0827, lng: 80.2707 }} zoom={17} className="h-64 w-full sm:h-80" onClick={(p) => setPin(p)} ariaLabel="Pick the report location">
          <InvalidateOnResize />
          {pin && <Recenter center={pin} />}
          {pin && <Marker position={[pin.lat, pin.lng]} icon={pinIcon('#dc2626', '!', 32)} draggable eventHandlers={{ dragend: (e) => { const ll = e.target.getLatLng(); setPin({ lat: ll.lat, lng: ll.lng }); } }} />}
        </BaseMap>
        <p className="mt-2 text-xs text-navy-500">{pin ? `${pin.lat.toFixed(5)}, ${pin.lng.toFixed(5)}` : 'Locating…'}</p>
        {errors.location && <p className="mt-1 text-xs font-medium text-danger-600">{errors.location}</p>}

        {similar.length > 0 && (
          <div className="mt-4 rounded-2xl border border-teal-200 bg-teal-50/60 p-4">
            <p className="text-sm font-semibold text-navy-900">Similar reports nearby</p>
            <p className="text-xs text-navy-600">If one of these is your issue, a "me too" raises its priority faster than a new report.</p>
            <ul className="mt-3 space-y-2">
              {similar.map((r) => (
                <li key={r.id} className="flex items-center justify-between gap-3 rounded-xl bg-white p-3 text-sm">
                  <span className="min-w-0">
                    <span className="block truncate font-medium text-navy-900">{r.description}</span>
                    <span className="text-xs text-navy-500">{r.statusLabel} · {formatDistance(r.distanceM)} away · {r.upvoteCount} upvotes</span>
                  </span>
                  <button type="button" onClick={() => upvote(r)} aria-pressed={r.upvotedByMe}
                    className={`chip shrink-0 ${r.upvotedByMe ? 'border-teal-500 bg-teal-100 text-teal-800' : 'border-navy-200 text-navy-700 hover:bg-navy-50'}`}>
                    <ThumbsUp className="h-3.5 w-3.5" aria-hidden="true" /> Me too
                  </button>
                </li>
              ))}
            </ul>
          </div>
        )}
      </Card>

      <Card>
        <CardHeader title="Photo (optional)" subtitle="JPEG, PNG or WebP, up to 5 MB." icon={Camera} />
        <input ref={fileRef} type="file" accept="image/jpeg,image/png,image/webp" capture="environment" className="sr-only" onChange={pickPhoto} aria-label="Choose photo" />
        {preview ? (
          <div className="flex items-center gap-4">
            <img src={preview} alt="Selected photo preview" className="h-28 w-28 rounded-2xl object-cover" />
            <div className="space-y-2">
              <p className="text-sm text-navy-700">{photo?.name}</p>
              <Button variant="secondary" size="sm" icon={Trash2} onClick={() => { setPhoto(null); setPreview(''); }}>
                Remove
              </Button>
            </div>
          </div>
        ) : (
          <button type="button" onClick={() => fileRef.current?.click()} className="flex w-full flex-col items-center gap-2 rounded-2xl border-2 border-dashed border-navy-200 py-8 text-sm text-navy-500 hover:border-teal-400 hover:bg-teal-50/40">
            <ImagePlus className="h-7 w-7 text-navy-400" aria-hidden="true" />
            Add a photo
          </button>
        )}
        {errors.photo && <p className="mt-2 text-xs font-medium text-danger-600">{errors.photo}</p>}
      </Card>

      <div className="flex justify-end">
        <Button type="submit" size="lg" icon={Send} loading={submitting} className="w-full sm:w-auto">
          Submit report
        </Button>
      </div>
    </form>
  );
}
