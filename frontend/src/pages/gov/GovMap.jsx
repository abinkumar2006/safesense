import MapExplorer from '../citizen/MapExplorer.jsx';

/** City-wide map for authorities: all layers, open reports and corridors. */
export default function GovMap() {
  return (
    <div className="space-y-4">
      <div>
        <h1 className="page-title">City map</h1>
        <p className="muted">Open reports, hotspots, faulty streetlights, corridors and the engine's risk grid. Tap anywhere for an explained score.</p>
      </div>
      <MapExplorer govMode />
    </div>
  );
}
