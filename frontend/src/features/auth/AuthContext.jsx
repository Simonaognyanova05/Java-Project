import { createContext, useContext, useEffect, useState } from 'react';
import { getSession, login, logout } from '../../services/authApi';

const AuthContext = createContext(null);
export const useAuth = () => useContext(AuthContext);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError('');
    getSession({ signal: controller.signal })
      .then((session) => {
        if (!controller.signal.aborted) setUser(session.authenticated ? { username: session.username } : null);
      })
      .catch(() => {
        if (!controller.signal.aborted) setError('Не можем да проверим сесията. Проверете връзката и опитайте отново.');
      })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [attempt]);

  useEffect(() => {
    const expire = () => setUser(null);
    window.addEventListener('auth:expired', expire);
    return () => window.removeEventListener('auth:expired', expire);
  }, []);

  const signIn = async (username, password) => {
    const session = await login(username, password);
    if (!session.authenticated) throw new Error('Входът не е потвърден. Опитайте отново.');
    setError('');
    setUser({ username: session.username });
  };
  const signOut = async () => {
    try { await logout(); } catch (requestError) {
      if (requestError.status !== 401) throw requestError;
    }
    setUser(null);
  };

  return <AuthContext.Provider value={{ user, loading, error, signIn, signOut,
    retry: () => setAttempt((current) => current + 1) }}>{children}</AuthContext.Provider>;
}
