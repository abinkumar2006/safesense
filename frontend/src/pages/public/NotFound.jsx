import { Link } from 'react-router-dom';
import { ShieldMark } from '../../components/ui/Logo.jsx';

export default function NotFound() {
  return (
    <div className="flex min-h-screen flex-col items-center justify-center px-6 text-center">
      <ShieldMark className="h-14 w-14" />
      <h1 className="mt-4 text-2xl font-bold text-navy-900">Page not found</h1>
      <p className="mt-2 text-sm text-navy-500">The page you're looking for doesn't exist or has moved.</p>
      <Link to="/" className="mt-6 rounded-xl bg-teal-600 px-5 py-2.5 text-sm font-semibold text-white hover:bg-teal-700">
        Go home
      </Link>
    </div>
  );
}
