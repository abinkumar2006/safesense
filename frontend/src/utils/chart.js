/**
 * Chart conventions (validated with the dataviz palette checker, light surface):
 * categorical slots are assigned in this fixed order and never cycled.
 * Safety green/amber/red stay reserved for safety states.
 */
export const SERIES = ['#3d5f9c', '#13a398'];
export const SINGLE = '#13a398';

export const axisProps = {
  tick: { fontSize: 11, fill: '#5f80b8' },
  axisLine: false,
  tickLine: false,
};

export const gridProps = { stroke: '#e2e9f5', strokeDasharray: '0', vertical: false };

export const tooltipProps = {
  contentStyle: { borderRadius: 12, border: '1px solid #e2e9f5', boxShadow: '0 8px 24px -8px rgba(19,32,61,.18)', fontSize: 12 },
  labelStyle: { color: '#13203d', fontWeight: 600 },
  itemStyle: { color: '#233b69' },
  cursor: { fill: '#f1f5fb' },
};

export const legendProps = {
  iconType: 'circle',
  iconSize: 8,
  wrapperStyle: { fontSize: 12, color: '#233b69' },
};
