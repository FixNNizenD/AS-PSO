import { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { api } from '../api';
import { connectWS, disconnectWS } from '../ws';

export default function Monitoring() {
  const { id } = useParams();
  const [session, setSession] = useState<any>(null);
  const [participants, setParticipants] = useState<any[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!id) return;
    Promise.all([
      api.sessionGet(Number(id)),
      api.sessionParticipants(Number(id)),
    ]).then(([sessionRes, participantsRes]) => {
      setSession(sessionRes.data as any);
      setParticipants((participantsRes.data as any[]) || []);
      setLoading(false);
      connectWS(
        () => {
          api.sessionParticipants(Number(id))
            .then((res) => setParticipants((res.data as any[]) || []))
            .catch((err) => console.error(err));
        },
        () => {},
        String(id)
      );
    }).catch((err) => {
      console.error(err);
      setLoading(false);
    });
  }, [id]);

  useEffect(() => () => disconnectWS(), []);

  if (loading) return <div className="p-6 text-center">Загрузка...</div>;
  if (!session) return <div className="p-6 text-center">Сессия не найдена</div>;

  return (
    <div className="p-6">
      <div className="flex justify-between items-center mb-6">
        <div>
          <h1 className="text-2xl font-bold">Мониторинг сессии</h1>
          <p className="text-gray-600">Код комнаты: {session.roomCode} | Статус: {session.status}</p>
        </div>
        <div className="flex gap-2">
          {session.status === 'PREPARING' || session.status === 'WAITING' && (
            <button
              onClick={() => api.sessionOpen(Number(id)).then(() => setSession({...session, status: 'WAITING'}))}
              className="bg-blue-600 hover:bg-blue-700 text-white px-4 py-2 rounded-md"
            >
                          Открыть комнату
            </button>
          )}
          {session.status === 'WAITING' && (
            <button
              onClick={() => api.sessionStart(Number(id)).then(() => setSession({...session, status: 'ACTIVE'}))}
              className="bg-green-600 hover:bg-green-700 text-white px-4 py-2 rounded-md"
            >
              Запустить сессию
            </button>
          )}
          {session.status === 'ACTIVE' && (
            <button
              onClick={() => api.sessionFinish(Number(id)).then(() => setSession({...session, status: 'FINISHED'}))}
              className="bg-red-600 hover:bg-red-700 text-white px-4 py-2 rounded-md"
            >
              Завершить сессию
            </button>
          )}
        </div>
      </div>

      <div className="bg-white p-4 rounded shadow mb-6">
        <h2 className="text-lg font-bold mb-2">Участники</h2>
        <table className="w-full">
          <thead>
            <tr className="border-b">
              <th className="text-left py-2">Имя</th>
              <th className="text-left py-2">Текущий узел</th>
              <th className="text-left py-2">Баллы</th>
              <th className="text-left py-2">Ошибки</th>
              <th className="text-left py-2">Попытки</th>
              <th className="text-left py-2">Статус</th>
            </tr>
          </thead>
          <tbody>
            {participants.map((p: any) => (
              <tr key={p.id} className="border-b">
                <td className="py-2">{p.displayName}</td>
                <td className="py-2">{p.currentNodeId ?? '—'}</td>
                <td className="py-2">{p.score}</td>
                <td className="py-2">{p.errorCount}</td>
                <td className="py-2">{p.totalAttempts ?? 0}</td>
                <td className="py-2">{p.finished ? 'Финиш' : 'В маршруте'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
