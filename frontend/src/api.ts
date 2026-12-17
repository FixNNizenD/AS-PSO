import { RatingDto, AuthResponse } from './types';

const API_BASE = import.meta.env.VITE_API_BASE_URL || '';

async function request<T>(
  input: RequestInfo | URL,
  init?: RequestInit
): Promise<{ data: T }> {
  const token = typeof localStorage !== 'undefined' ? localStorage.getItem('aspso_token') : null;
  const headers: HeadersInit = {
    'Content-Type': 'application/json',
    ...(init?.headers || {}),
  };
  if (token) {
    (headers as Record<string, string>)['Authorization'] = 'Bearer ' + token;
  }
  const res = await fetch(String(input), { ...init, headers });
  if (!res.ok) {
    const err = await res.json().catch(() => ({ error: res.statusText }));
    throw new Error(err.error || 'Request failed');
  }
  const payload: any = await res.json().catch(() => null);
  if (payload && typeof payload === 'object' && 'success' in payload) {
    if (!payload.success) {
      throw new Error(payload.error || 'Request failed');
    }
    return { data: payload.data };
  }
  return { data: payload };
}

export const api = {
  authLogin: (username: string, password: string) =>
    request<AuthResponse>(`${API_BASE}/api/auth/login`, {
      method: 'POST',
      body: JSON.stringify({ username, password }),
    }),

  mapsList: () =>
    request<any[]>(
      `${API_BASE}/api/maps`
    ),

  mapCreate: (title: string) =>
    request(`${API_BASE}/api/maps`, {
      method: 'POST',
      body: JSON.stringify({ title }),
    }),

  mapGet: (mapId: number) =>
    request(`${API_BASE}/api/maps/${mapId}`),

  mapUpdate: (mapId: number, title: string) =>
    request(`${API_BASE}/api/maps/${mapId}`, {
      method: 'PUT',
      body: JSON.stringify({ title }),
    }),

  mapAddNode: (mapId: number, body: any) =>
    request(`${API_BASE}/api/maps/${mapId}/nodes`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  mapAddEdge: (mapId: number, body: any) =>
    request(`${API_BASE}/api/maps/${mapId}/edges`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  mapUpdateNode: (mapId: number, nodeId: number, body: any) =>
    request(`${API_BASE}/api/maps/${mapId}/nodes/${nodeId}`, {
      method: 'PUT',
      body: JSON.stringify(body),
    }),

  mapUpdateEdge: (mapId: number, edgeId: number, body: any) =>
    request(`${API_BASE}/api/maps/${mapId}/edges/${edgeId}`, {
      method: 'PUT',
      body: JSON.stringify(body),
    }),

  mapDeleteNode: (mapId: number, nodeId: number) =>
    request(`${API_BASE}/api/maps/${mapId}/nodes/${nodeId}`, {
      method: 'DELETE',
    }),

  mapDeleteEdge: (mapId: number, edgeId: number) =>
    request(`${API_BASE}/api/maps/${mapId}/edges/${edgeId}`, {
      method: 'DELETE',
    }),

  mapDelete: (mapId: number) =>
    request(`${API_BASE}/api/maps/${mapId}`, {
      method: 'DELETE',
    }),

  mapValidate: (mapId: number) =>
    request(`${API_BASE}/api/maps/${mapId}/validate`, {
      method: 'POST',
    }),

  sessionsList: () =>
    request(`${API_BASE}/api/sessions`),

  sessionGet: (sessionId: number) =>
    request(`${API_BASE}/api/sessions/${sessionId}`),

  sessionCreate: (mapId: number, durationSec: number, weightsConfig?: Record<string, unknown>) =>
    request(`${API_BASE}/api/sessions`, {
      method: 'POST',
      body: JSON.stringify({ mapId, durationSec, weightsConfig }),
    }),

  sessionStart: (sessionId: number) =>
    request(`${API_BASE}/api/sessions/${sessionId}/start`, {
      method: 'POST',
    }),

  sessionFinish: (sessionId: number) =>
    request(`${API_BASE}/api/sessions/${sessionId}/finish`, {
      method: 'POST',
    }),

  sessionOpen: (sessionId: number) =>
    request(`${API_BASE}/api/sessions/${sessionId}/open`, {
      method: 'POST',
    }),

  sessionDelete: (sessionId: number) =>
    request(`${API_BASE}/api/sessions/${sessionId}`, {
      method: 'DELETE',
    }),

  sessionJoin: (roomCode: string, displayName: string) =>
    request(`${API_BASE}/api/sessions/participants/join`, {
      method: 'POST',
      body: JSON.stringify({ roomCode, displayName }),
    }),

  sessionParticipants: (sessionId: number) =>
    request(`${API_BASE}/api/sessions/${sessionId}/participants`),

  participantMe: (guestToken: string) =>
    request(`${API_BASE}/api/sessions/participants/me?guestToken=${encodeURIComponent(guestToken)}`),

  gameplayInitialize: (guestToken: string, startNodeId?: number) =>
    request(`${API_BASE}/api/gameplay/initialize${startNodeId ? `?startNodeId=${startNodeId}` : ''}`, {
      method: 'POST',
      headers: { 'X-Guest-Token': guestToken },
    }),

  gameplayAnswer: (guestToken: string, requestId: string, nodeId: number, answer: Record<string, unknown>) =>
    request(`${API_BASE}/api/gameplay/answer`, {
      method: 'POST',
      headers: { 'X-Guest-Token': guestToken },
      body: JSON.stringify({ requestId, nodeId, answer }),
    }),

  gameplayChooseRoute: (guestToken: string, nodeId: number) =>
    request(`${API_BASE}/api/gameplay/choose-route`, {
      method: 'POST',
      headers: { 'X-Guest-Token': guestToken },
      body: JSON.stringify({ nodeId }),
    }),

  gameplayState: (guestToken: string) =>
    request(`${API_BASE}/api/gameplay/state`, {
      headers: { 'X-Guest-Token': guestToken },
    }),

  ratingGet: (sessionId: number) =>
    request<RatingDto>(`${API_BASE}/api/sessions/${sessionId}/rating`),

  ratingExport: (sessionId: number) => {
    const token = typeof localStorage !== 'undefined' ? localStorage.getItem('aspso_token') : null;
    return fetch(`${API_BASE}/api/sessions/${sessionId}/rating/export.csv`, {
      headers: token ? { Authorization: `Bearer ${token}` } : {},
    });
  },
};
