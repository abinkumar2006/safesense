import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext.jsx';
import { ShieldMark } from './ui/Logo.jsx';

/** Route guard by authentication and role. */
export default function ProtectedRoute({ role, children }) {
  const { user, loading } = useAuth();
  const location = useLocation();

  if (loading) {
    return (
      <div className="flex min-h-screen flex-col items-center justify-center gap-3" role="status" aria-label="Loading">
        <ShieldMark className="h-12 w-12 animate-pulse" />
        <p className="text-sm text-navy-500">Loading SAFE SENSE…</p>
      </div>
    );
  }
  if (!user) return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />;
  if (role && user.role !== role) return <Navigate to={user.role === 'GOVERNMENT' ? '/gov' : '/app'} replace />;
  return children;
}
