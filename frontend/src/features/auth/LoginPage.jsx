import { useEffect, useState } from 'react';
import { Link, Navigate, useLocation } from 'react-router-dom';
import { useAuth } from './AuthContext';
import { SessionState } from './RequireAdmin';
import Button from '../../components/ui/Button';
import styles from './LoginPage.module.css';

export default function LoginPage() {
  const { user, loading, error: sessionError, signIn } = useAuth();
  const location = useLocation();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const from = location.state?.from;
  const destination = typeof from === 'string' && from.startsWith('/') && !from.startsWith('//')
    && !from.startsWith('/login') && !from.includes('\\') ? from : '/dashboard';

  useEffect(() => { document.title = 'Вход за администратор · Smart Shipment Tracking'; }, []);

  const submit = async (event) => {
    event.preventDefault();
    if (submitting) return;
    setSubmitting(true);
    setError('');
    try { await signIn(username.trim(), password); } catch (requestError) {
      setPassword('');
      setError(requestError.status === 401 ? 'Грешно потребителско име или парола.'
        : requestError.status === 403 ? 'Сесията за вход е изтекла. Презаредете страницата и опитайте отново.'
          : 'Входът не успя. Проверете връзката и опитайте отново.');
    } finally { setSubmitting(false); }
  };

  if (loading || sessionError) return <SessionState />;
  if (user) return <Navigate to={destination} replace />;

  return <main className={styles.page}>
    <section className={styles.card} aria-labelledby="login-title">
      <p className={styles.brand}>Smart Shipment <span>Tracking</span></p>
      <h1 id="login-title">Вход за администратор</h1>
      <p className={styles.intro}>Влезте, за да управлявате пратки, курсове и доставки.</p>
      <form onSubmit={submit}>
        <label htmlFor="admin-username">Потребителско име</label>
        <input id="admin-username" name="username" autoComplete="username" autoCapitalize="none"
          spellCheck={false} required value={username} disabled={submitting}
          onChange={(event) => setUsername(event.target.value)} />
        <label htmlFor="admin-password">Парола</label>
        <input id="admin-password" name="password" type="password" autoComplete="current-password"
          required value={password} disabled={submitting} onChange={(event) => setPassword(event.target.value)} />
        {error && <p className={styles.error} role="alert">{error}</p>}
        <Button type="submit" fullWidth loading={submitting} loadingText="Влизане…" disabled={!username.trim() || !password}>Влез</Button>
      </form>
      <Link to="/tracking" className={styles.trackingLink}>Проследете пратка без вход →</Link>
    </section>
  </main>;
}
