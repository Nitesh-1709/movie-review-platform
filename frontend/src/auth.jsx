import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { get } from './api.js';

const Ctx = createContext(null);
export const useAuth = () => useContext(Ctx);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(undefined); // undefined = still loading, null = signed out

  const refresh = useCallback(async () => {
    try {
      setUser(await get('/auth/me'));
    } catch {
      setUser(null);
    }
  }, []);

  useEffect(() => {
    refresh();
    const t = setInterval(refresh, 60000);
    return () => clearInterval(t);
  }, [refresh]);

  return <Ctx.Provider value={{ user, setUser, refresh }}>{children}</Ctx.Provider>;
}
