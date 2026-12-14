import { useState, useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api';
import { connectWS, disconnectWS } from '../ws';

export default function Gameplay() {
  const navigate = useNavigate();
  const guestToken = localStorage.getItem('aspso_guest_token');
  const [state, setState] = useState<any>(null);
  const [loading, setLoading] = useState(true);
  const [answer, setAnswer] = useState('');
  const [startedAt, setStartedAt] = useState(() => Date.now());
  const wsConnectedRef = useRef(false);

  useEffect(() => {
    if (!guestToken) {
      navigate('/join');
      return;
    }
    loadState();
    return () => disconnectWS();
  }, [guestToken]);

  const loadState = async () => {
    try {
      await api.gameplayInitialize(guestToken!);
      const res = await api.gameplayState(guestToken!);
      setState(res.data as any);
      const sessionId = (res.data as any)?.sessionId;
      if (sessionId && !wsConnectedRef.current) {
        connectWS(
          (msg: any) => {
            const next = msg?.state ?? msg;
            setState((prev: any) => (prev ? { ...prev, ...next } : prev));
          },
          () => {},
          String(sessionId)
        );
        wsConnectedRef.current = true;
      }
      setLoading(false);
    } catch (err: any) {
      setLoading(false);
    }
  };

  const submitAnswer = async () => {
    if (!state) return;
    try {
      await api.gameplayAnswer(guestToken!, crypto.randomUUID(), state.currentNodeId || 0, {
        selectedOption: answer,
        timeSpentSec: Math.max(1, Math.round((Date.now() - startedAt) / 1000)),
      });
      setStartedAt(Date.now());
      loadState();
      setAnswer('');
    } catch (err: any) {
      alert(err.message);
    }
  };

  if (loading) return <div className="p-6 text-center">Загрузка...</div>;
  if (!guestToken) return <div className="p-6 text-center">Необходимо присоединиться к сессии</div>;

  return (
    <div className="p-6">
      <h1 className="text-2xl font-bold mb-4">Прохождение маршрута</h1>
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        <div className="lg:col-span-4">
          <div className="bg-white p-4 rounded shadow">
            <h2 className="text-lg font-bold mb-2">Статус</h2>
            <p>Счёт: <span className="font-bold text-blue-600">{state?.score ?? 0}</span></p>
            <p>Ошибок: <span className="text-red-600 font-bold">{state?.errorCount ?? 0}</span></p>
            <p>Попыток: {state?.totalAttempts ?? 0}</p>
            <p>Текущий узел: {state?.currentNodeId ?? '—'}</p>
            {state?.finished && <p className="text-green-600 font-bold">Финиш достигнут!</p>}
          </div>
        </div>
        <div className="lg:col-span-8">
          <div className="bg-white p-4 rounded shadow">
            <h2 className="text-lg font-bold mb-2">Задание</h2>
            <p className="mb-4">{state?.question || 'Выберите или введите вариант ответа:'}</p>
            {Array.isArray(state?.options) && state.options.length > 0 && (
              <div className="space-y-2 mb-4">
                {state.options.map((option: string) => (
                  <button
                    key={option}
                    type="button"
                    onClick={() => setAnswer(option)}
                    className={`block w-full text-left px-3 py-2 border rounded-md ${answer === option ? 'border-blue-600 bg-blue-50' : 'border-gray-300 hover:bg-gray-50'}`}
                  >
                    {option}
                  </button>
                ))}
              </div>
            )}
            <div className="space-y-2">
              <input
                type="text"
                value={answer}
                onChange={(e) => setAnswer(e.target.value)}
                className="w-full px-3 py-2 border border-gray-300 rounded-md"
                placeholder="Введите вариант ответа"
              />
              <button
                onClick={submitAnswer}
                className="w-full bg-blue-600 hover:bg-blue-700 text-white py-2 rounded-md"
              >
                Отправить ответ
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
