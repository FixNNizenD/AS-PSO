import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import { useAuthStore } from './store';
import Login from './pages/Login';
import MapEditor from './pages/MapEditor';
import SessionCreate from './pages/SessionCreate';
import SessionJoin from './pages/SessionJoin';
import Gameplay from './pages/Gameplay';
import Monitoring from './pages/Monitoring';
import Rating from './pages/Rating';

function requireTeacher(Component: React.ComponentType<any>) {
  return function (props: any) {
    const { user } = useAuthStore();
    if (!user || user.role !== 'TEACHER') return <Navigate to="/login" replace />;
    return <Component {...props} />;
  };
}

const TeacherMapEditor = requireTeacher(MapEditor);
const TeacherSessionCreate = requireTeacher(SessionCreate);
const TeacherMonitoring = requireTeacher(Monitoring);
const TeacherRating = requireTeacher(Rating);

export default function App() {
  const { user } = useAuthStore();

  return (
    <BrowserRouter>
      <div className="min-h-screen bg-gray-50">
        <Routes>
          <Route path="/login" element={user ? <Navigate to="/maps" replace /> : <Login />} />
          <Route path="/maps" element={<TeacherMapEditor />} />
          <Route path="/maps/:id" element={<TeacherMapEditor />} />
          <Route path="/sessions/create" element={<TeacherSessionCreate />} />
          <Route path="/sessions/:id/monitor" element={<TeacherMonitoring />} />
          <Route path="/sessions/:id/rating" element={<TeacherRating />} />
          <Route path="/join" element={<SessionJoin />} />
          <Route path="/gameplay" element={<Gameplay />} />
          <Route path="/" element={<Navigate to="/login" replace />} />
        </Routes>
      </div>
    </BrowserRouter>
  );
}
