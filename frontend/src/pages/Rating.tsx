import { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { api } from '../api';

export default function Rating() {
  const { id } = useParams();
  const [rating, setRating] = useState<any>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!id) return;
    api.ratingGet(Number(id)).then((res) => {
      setRating(res.data);
      setLoading(false);
    }).catch((err) => {
      console.error(err);
      setLoading(false);
    });
  }, [id]);

  if (loading) return <div className="p-6 text-center">Загрузка...</div>;
  if (!rating) return <div className="p-6 text-center">Нет данных</div>;

  return (
    <div className="p-6">
      <h1 className="text-2xl font-bold mb-4">Итоговый рейтинг сессии #{id}</h1>
      <div className="bg-white p-4 rounded shadow">
        <table className="w-full">
          <thead>
            <tr className="border-b">
              <th className="text-left py-2">Место</th>
              <th className="text-left py-2">Участник</th>
              <th className="text-left py-2">Тип</th>
              <th className="text-left py-2">Рейтинг</th>
              <th className="text-left py-2">Баллы</th>
              <th className="text-left py-2">Ошибки</th>
              <th className="text-left py-2">Финиш</th>
            </tr>
          </thead>
          <tbody>
            {rating.entries.map((e: any) => (
              <tr key={e.displayName + e.place} className="border-b">
                <td className="py-2">{e.place}</td>
                <td className="py-2">{e.displayName}</td>
                <td className="py-2">{e.isGuest ? 'Гость' : 'Пользователь'}</td>
                <td className="py-2">{e.compositeRating?.toFixed(2) ?? '—'}</td>
                <td className="py-2">{e.score}</td>
                <td className="py-2">{e.errorCount}</td>
                <td className="py-2">{e.finished ? 'Да' : 'Нет'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <button
        onClick={() => {
          api.ratingExport(Number(id)).then(async (res) => {
            const blob = await res.blob();
            const url = URL.createObjectURL(blob);
            const a = document.createElement('a');
            a.href = url;
            a.download = `rating_session_${id}.csv`;
            a.click();
            URL.revokeObjectURL(url);
          }).catch((err: any) => alert(err.message));
        }}
        className="mt-4 bg-blue-600 hover:bg-blue-700 text-white px-4 py-2 rounded-md"
      >
        Скачать CSV
      </button>
    </div>
  );
}
