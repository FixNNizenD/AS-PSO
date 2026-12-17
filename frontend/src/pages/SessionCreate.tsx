import { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api';

export default function SessionCreate() {
  const [mapId, setMapId] = useState<number | null>(null);
  const [durationSec, setDurationSec] = useState(600);
  const [loading, setLoading] = useState(false);
  const [created, setCreated] = useState<{ id: number; roomCode: string; mapId: number } | null>(null);
  const navigate = useNavigate();

  const [maps, setMaps] = useState<any[]>([]);

  useEffect(() => {
    api.mapsList()
      .then((res) => setMaps(((res.data as any[]) || [])))
      .catch((err) => console.error('Failed to load maps', err));
  }, []);

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!mapId) return;
    setLoading(true);
    try {
      const res = await api.sessionCreate(mapId, durationSec);
      const data = res.data as any;
      setCreated({ id: data.id, roomCode: data.roomCode, mapId: data.mapId });
    } catch (err: any) {
      alert(err.message);
    } finally {
      setLoading(false);
    }
  };

  const goToMonitor = () => {
    if (created) navigate(`/sessions/${created.id}/monitor`);
  };

  return (
    <div className="p-6 max-w-xl">
      <h1 className="text-2xl font-bold mb-6">Создание соревновательной сессии</h1>

      {!created ? (
        <form onSubmit={handleCreate} className="bg-white p-6 rounded-lg shadow space-y-4">
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Маршрутная карта</label>
            <select
              value={mapId ?? ''}
              onChange={(e) => setMapId(e.target.value ? Number(e.target.value) : null)}
              className="w-full px-3 py-2 border border-gray-300 rounded-md"
            >
              <option value="">Выберите карту</option>
              {maps.map((m) => (
                <option key={m.id} value={m.id}>
                  {m.title} (ID: {m.id})
                </option>
              ))}
            </select>
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Длительность сессии (сек)</label>
            <input
              type="number"
              value={durationSec}
              onChange={(e) => setDurationSec(Number(e.target.value))}
              className="w-full px-3 py-2 border border-gray-300 rounded-md"
            />
          </div>
          <button
            type="submit"
            disabled={loading || !mapId}
            className="w-full bg-blue-600 hover:bg-blue-700 disabled:bg-gray-300 text-white py-2 rounded-md font-medium"
          >
            {loading ? 'Создание...' : 'Создать сессию'}
          </button>
        </form>
      ) : (
        <div className="bg-green-50 border border-green-200 p-6 rounded-lg shadow space-y-4">
          <h2 className="text-lg font-bold text-green-800">Сессия создана</h2>
          <p className="text-gray-700">
            ID сессии: <span className="font-mono font-semibold">#{created.id}</span> | Карта: #{created.mapId}
          </p>
          <div className="bg-white p-4 rounded border border-green-200">
            <label className="block text-sm font-medium text-gray-700 mb-1">Код комнаты для гостей</label>
            <div className="flex gap-2">
              <input
                type="text"
                value={created.roomCode}
                readOnly
                className="flex-1 px-3 py-2 border border-gray-300 rounded-md font-mono font-bold text-green-700 bg-gray-50"
              />
              <button
                onClick={() => {
                  navigator.clipboard.writeText(created.roomCode);
                }}
                className="bg-green-600 hover:bg-green-700 text-white px-4 py-2 rounded-md"
              >
                Копировать
              </button>
            </div>
            <p className="text-sm text-gray-500 mt-2">
              Перешлите код гостям — они введут его на странице входа /join.
            </p>
          </div>
          <div className="flex gap-3">
            <button
              onClick={goToMonitor}
              className="bg-blue-600 hover:bg-blue-700 text-white px-4 py-2 rounded-md font-medium"
            >
              Перейти к мониторингу
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
