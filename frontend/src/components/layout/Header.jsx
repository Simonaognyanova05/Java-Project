import { Link } from 'react-router-dom';
import { useState } from 'react';
import { useAuth } from '../../features/auth/AuthContext';
import Button from '../ui/Button';
import NavigationIcon from './NavigationIcon';
import styles from './AppLayout.module.css';

export default function Header({ metadata, isMobile, menuOpen, onToggleMenu, menuButtonRef }) {
  const { user, signOut } = useAuth();
  const [loggingOut, setLoggingOut] = useState(false);
  const [error, setError] = useState('');
  const leave = async () => {
    setLoggingOut(true);
    setError('');
    try { await signOut(); } catch {
      setError('Изходът не успя. Опитайте отново.');
    } finally { setLoggingOut(false); }
  };
  return (
    <header className={styles.header}>
      {isMobile && <button ref={menuButtonRef} type="button" className={styles.iconButton} aria-label="Отвори навигацията" aria-controls="primary-sidebar" aria-expanded={menuOpen} onClick={onToggleMenu}><NavigationIcon name="menu" /></button>}
      <nav aria-label="Път до текущата страница" className={styles.breadcrumbs}>
        <Link to={metadata.parent}>{metadata.section}</Link>
        <span aria-hidden="true">/</span>
        <span aria-current="page">{metadata.title}</span>
      </nav>
      <div className={styles.account}>
        <span className={styles.headerLabel}>{user.username}</span>
        {error && <span role="alert">{error}</span>}
        <Button variant="ghost" loading={loggingOut} loadingText="Излизане…" onClick={leave}>Изход</Button>
      </div>
    </header>
  );
}
