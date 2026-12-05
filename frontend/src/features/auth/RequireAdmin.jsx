import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { useAuth } from './AuthContext';
import Button from '../../components/ui/Button';
import styles from './LoginPage.module.css';

export function SessionState() {
  const { loading, error, retry } = useAuth();
  return <main className={styles.page}><section className={styles.card}>
    {loading ? <p role="status">Проверка на сесията…</p> : <div role="alert">
      <p>{error}</p><Button onClick={retry}>Опитай отново</Button>
    </div>}
  </section></main>;
}

export default function RequireAdmin() {
  const { user, loading, error } = useAuth();
  const location = useLocation();
  if (loading || error) return <SessionState />;
  if (!user) return <Navigate to="/login" replace state={{ from: location.pathname + location.search + location.hash }} />;
  return <Outlet />;
}
