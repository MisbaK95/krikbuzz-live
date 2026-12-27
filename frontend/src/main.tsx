import { createRoot } from 'react-dom/client';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import Auth from './pages/Auth';
import Match from './pages/Match';
import { loadSession } from './api';
import './index.css';

function Guard() {
  return loadSession() ? <Match /> : <Navigate to="/login" replace />;
}

createRoot(document.getElementById('root')!).render(
  <BrowserRouter>
    <Routes>
      <Route path="/" element={<Guard />} />
      <Route path="/login" element={<Auth key="login" mode="login" />} />
      <Route path="/signup" element={<Auth key="signup" mode="signup" />} />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  </BrowserRouter>,
);

if ('serviceWorker' in navigator && import.meta.env.PROD) navigator.serviceWorker.register('/sw.js').catch(() => {});
