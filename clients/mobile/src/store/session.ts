import { create } from 'zustand';
import { createJSONStorage, persist } from 'zustand/middleware';
import AsyncStorage from '@react-native-async-storage/async-storage';
import { type Lang, SESSION_STORE, withLang, withToken } from './transitions';

// Local UI state (ADR-0010: Zustand). Server state stays in TanStack Query.
type Session = {
  token: string | null;
  lang: Lang | null;
  setToken: (token: string | null) => void;
  setLang: (lang: Lang) => void;
};

export const useSession = create<Session>()(
  persist(
    (set) => ({
      token: null,
      lang: null,
      setToken: (token) => set(withToken(token)),
      setLang: (lang) => set(withLang(lang)),
    }),
    { name: SESSION_STORE, storage: createJSONStorage(() => AsyncStorage) },
  ),
);
