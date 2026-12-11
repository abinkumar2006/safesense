/** Safety score bands: 70-100 Relatively Safe, 40-69 Exercise Caution, 0-39 High Risk. */
export function bandOf(score) {
  if (score == null || Number.isNaN(score)) return BANDS.UNKNOWN;
  if (score >= 70) return BANDS.SAFE;
  if (score >= 40) return BANDS.CAUTION;
  return BANDS.HIGH_RISK;
}

export const BANDS = {
  SAFE: {
    key: 'SAFE',
    label: 'Relatively Safe',
    hex: '#16a34a',
    text: 'text-safe-700',
    bg: 'bg-safe-50',
    border: 'border-safe-500/30',
    solid: 'bg-safe-500',
  },
  CAUTION: {
    key: 'CAUTION',
    label: 'Exercise Caution',
    hex: '#d97706',
    text: 'text-caution-700',
    bg: 'bg-caution-50',
    border: 'border-caution-500/30',
    solid: 'bg-caution-500',
  },
  HIGH_RISK: {
    key: 'HIGH_RISK',
    label: 'High Risk',
    hex: '#dc2626',
    text: 'text-danger-700',
    bg: 'bg-danger-50',
    border: 'border-danger-500/30',
    solid: 'bg-danger-500',
  },
  UNKNOWN: {
    key: 'UNKNOWN',
    label: 'Unknown',
    hex: '#94acd4',
    text: 'text-navy-500',
    bg: 'bg-navy-50',
    border: 'border-navy-200',
    solid: 'bg-navy-300',
  },
};

export function bandByKey(key) {
  return BANDS[key] || BANDS.UNKNOWN;
}

/** Continuous colour for heat cells (red -> amber -> green). */
export function scoreColor(score) {
  return bandOf(score).hex;
}
