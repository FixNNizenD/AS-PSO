import { create } from 'zustand';
import { persist } from 'zustand/middleware';
import { User } from './types';

interface AuthState {
  user: User | null;
  token: string | null;
  setAuth: (user: User, token: string) => void;
  logout: () => void;
}

export const useAuthStore = create<AuthState>()(
  persist(
    (set) => ({
      user: null,
      token: null,
      setAuth: (user, token) => set({ user, token }),
      logout: () => set({ user: null, token: null }),
    }),
    { name: 'aspso-auth' }
  )
);

interface SessionState {
  roomCode: string | null;
  guestToken: string | null;
  participantId: number | null;
  setSession: (roomCode: string, guestToken: string, participantId: number) => void;
  clearSession: () => void;
}

export const useSessionStore = create<SessionState>((set) => ({
  roomCode: null,
  guestToken: null,
  participantId: null,
  setSession: (roomCode, guestToken, participantId) =>
    set({ roomCode, guestToken, participantId }),
  clearSession: () => set({ roomCode: null, guestToken: null, participantId: null }),
}));

interface GameplayState {
  currentNodeId: number | null;
  score: number;
  errorCount: number;
  setGameplay: (nodeId: number | null, score: number, errorCount: number) => void;
}

export const useGameplayStore = create<GameplayState>((set) => ({
  currentNodeId: null,
  score: 0,
  errorCount: 0,
  setGameplay: (nodeId, score, errorCount) =>
    set({ currentNodeId: nodeId, score, errorCount }),
}));
