import { AlertTriangle, Car, Construction, HelpCircle, Lightbulb, ShieldAlert } from 'lucide-react';

export const DEMO_CENTER = {
  lat: Number(import.meta.env.VITE_DEMO_CENTER_LAT || import.meta.env.DEMO_CENTER_LAT || 13.0827),
  lng: Number(import.meta.env.VITE_DEMO_CENTER_LNG || import.meta.env.DEMO_CENTER_LNG || 80.2707),
  label: 'Demo location (Chennai Central)',
};

export const CATEGORIES = [
  { value: 'FAULTY_STREETLIGHT', label: 'Faulty streetlight', icon: Lightbulb },
  { value: 'DAMAGED_ROAD', label: 'Damaged road', icon: Construction },
  { value: 'UNSAFE_LOCATION', label: 'Unsafe location', icon: AlertTriangle },
  { value: 'TRAFFIC_ISSUE', label: 'Traffic issue', icon: Car },
  { value: 'HARASSMENT_INCIDENT', label: 'Harassment / incident', icon: ShieldAlert },
  { value: 'OTHER', label: 'Other', icon: HelpCircle },
];

export const CATEGORY_BY_VALUE = Object.fromEntries(CATEGORIES.map((c) => [c.value, c]));

export const STATUSES = [
  { value: 'REPORTED', label: 'Reported' },
  { value: 'VERIFIED', label: 'Verified' },
  { value: 'ASSIGNED', label: 'Assigned' },
  { value: 'IN_PROGRESS', label: 'In progress' },
  { value: 'RESOLVED', label: 'Resolved' },
];

export const STATUS_LABEL = Object.fromEntries(STATUSES.map((s) => [s.value, s.label]));

export const STATUS_TONE = {
  REPORTED: 'neutral',
  VERIFIED: 'info',
  ASSIGNED: 'info',
  IN_PROGRESS: 'warning',
  RESOLVED: 'success',
  DETECTED: 'danger',
};

export const DEPARTMENTS = [
  'Electrical Dept — Zone 5',
  'Electrical Dept — Zone 6',
  'Roads Dept',
  'Storm Water Drains Dept',
  'Traffic Police',
  'Police — Local station',
  'Corporation — Zone 5',
  'Solid Waste Management',
];

export const FACILITY_LABEL = { POLICE: 'Police station', HOSPITAL: 'Hospital', FIRE: 'Fire station' };

export const MAX_PHOTO_BYTES = 5 * 1024 * 1024;
export const PHOTO_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
