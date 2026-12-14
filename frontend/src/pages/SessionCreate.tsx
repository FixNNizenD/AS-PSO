import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api';

export default function SessionCreate() {
  const [mapId, setMapId] = useState<number | null>(null);
  const [durationSec, setDurationSec] = useState(600);
  const [loading, setLoading] = useState(false);
  const navigate = useNavigate();

  const [maps, setMaps] = useState<any[]>([]);

  useEffectLoad();

  async function useEffectLoad() {
    try {
      const res = await api.mapsList();
      setMaps(((res.data as any[]) || []));
    } catch (err: any) {
      console.error('Failed to load maps', err);
    }
  }

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!mapId) return;
    setLoading(true);
    try {
      const res = await api.sessionCreate(mapId, durationSec);
      navigate(`/sessions/${(res.data as any).id}/monitor`);
    } catch (err: any) {
      alert(err.message);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="p-6 max-w-xl">
      <h1 className="text-2xl font-bold mb-6">Создание соревновательной сессии</h1>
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
    </div>
  );
}
