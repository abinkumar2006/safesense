import { Navigate, Route, Routes } from 'react-router-dom';
import ProtectedRoute from './components/ProtectedRoute.jsx';
import CitizenLayout from './components/layout/CitizenLayout.jsx';
import GovLayout from './components/layout/GovLayout.jsx';
import { useAuth } from './context/AuthContext.jsx';

import Landing from './pages/public/Landing.jsx';
import Login from './pages/public/Login.jsx';
import Register from './pages/public/Register.jsx';
import TrackPublic from './pages/public/TrackPublic.jsx';
import NotFound from './pages/public/NotFound.jsx';

import Home from './pages/citizen/Home.jsx';
import SafeRoute from './pages/citizen/SafeRoute.jsx';
import MapExplorer from './pages/citizen/MapExplorer.jsx';
import ReportIssue from './pages/citizen/ReportIssue.jsx';
import MyReports from './pages/citizen/MyReports.jsx';
import Guardians from './pages/citizen/Guardians.jsx';
import Journey from './pages/citizen/Journey.jsx';
import NearbyHelp from './pages/citizen/NearbyHelp.jsx';
import Notifications from './pages/citizen/Notifications.jsx';
import Profile from './pages/citizen/Profile.jsx';

import GovDashboard from './pages/gov/GovDashboard.jsx';
import IssueQueue from './pages/gov/IssueQueue.jsx';
import Corridors from './pages/gov/Corridors.jsx';
import ImpactTracker from './pages/gov/ImpactTracker.jsx';
import GovMap from './pages/gov/GovMap.jsx';

/** Sends a logged-in user to their home area; guests see the landing page. */
function HomeRedirect() {
  const { user } = useAuth();
  if (!user) return <Landing />;
  return <Navigate to={user.role === 'GOVERNMENT' ? '/gov' : '/app'} replace />;
}

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<HomeRedirect />} />
      <Route path="/welcome" element={<Landing />} />
      <Route path="/login" element={<Login />} />
      <Route path="/register" element={<Register />} />
      <Route path="/track/:token" element={<TrackPublic />} />

      <Route
        path="/app"
        element={
          <ProtectedRoute role="CITIZEN">
            <CitizenLayout />
          </ProtectedRoute>
        }
      >
        <Route index element={<Home />} />
        <Route path="route" element={<SafeRoute />} />
        <Route path="map" element={<MapExplorer />} />
        <Route path="report" element={<ReportIssue />} />
        <Route path="reports" element={<MyReports />} />
        <Route path="guardians" element={<Guardians />} />
        <Route path="journey" element={<Journey />} />
        <Route path="help" element={<NearbyHelp />} />
        <Route path="notifications" element={<Notifications />} />
        <Route path="profile" element={<Profile />} />
      </Route>

      <Route
        path="/gov"
        element={
          <ProtectedRoute role="GOVERNMENT">
            <GovLayout />
          </ProtectedRoute>
        }
      >
        <Route index element={<GovDashboard />} />
        <Route path="issues" element={<IssueQueue />} />
        <Route path="corridors" element={<Corridors />} />
        <Route path="impact" element={<ImpactTracker />} />
        <Route path="map" element={<GovMap />} />
        <Route path="notifications" element={<Notifications />} />
      </Route>

      <Route path="*" element={<NotFound />} />
    </Routes>
  );
}
