import { Client, Message } from '@stomp/stompjs';
import SockJS from 'sockjs-client';

let client: Client | null = null;

export function connectWS(
  onMessage: (message: any) => void,
  onLeaderboard: (message: any) => void,
  sessionId: string
) {
  const apiBase = import.meta.env.VITE_API_BASE_URL || '';
  const socket = new SockJS(`${apiBase}/ws`);
  client = new Client({
    webSocketFactory: () => socket,
    connectHeaders: {},
    onConnect: () => {
      client?.subscribe(`/topic/session/${sessionId}/state`, (msg: Message) => {
        try {
          onMessage(JSON.parse(msg.body));
        } catch {
          onMessage(msg.body);
        }
      });
      client?.subscribe(`/topic/session/${sessionId}/leaderboard`, (msg: Message) => {
        try {
          onLeaderboard(JSON.parse(msg.body));
        } catch {
          onLeaderboard(msg.body);
        }
      });
    },
  });
  client.activate();
  return client;
}

export function disconnectWS() {
  if (client) {
    client.deactivate();
    client = null;
  }
}
