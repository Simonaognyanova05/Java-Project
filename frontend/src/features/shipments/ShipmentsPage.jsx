import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import Button from '../../components/ui/Button';
import DataTable from '../../components/ui/DataTable';
import FormField from '../../components/ui/FormField';
import StatusBadge from '../../components/StatusBadge';
import { getShipments } from '../../services/shipmentApi';
import { SHIPMENT_STATUS_SEQUENCE, shipmentStatusLabel } from '../../constants/shipmentStatuses';
import { formatDateTime } from '../../utils/dateFormat';
import styles from './ShipmentsPage.module.css';

const emptyFilters = { trackingNumber: '', status: '' };
const pageSize = 20;

export default function ShipmentsPage() {
  const [draft, setDraft] = useState(emptyFilters);
  const [filters, setFilters] = useState(emptyFilters);
  const [page, setPage] = useState(0);
  const [result, setResult] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    let active = true;
    setLoading(true); setError('');
    getShipments({ ...filters, page, size: pageSize }, { signal: controller.signal })
      .then((data) => { if (active) setResult(data); })
      .catch((failure) => { if (active && failure.name !== 'AbortError') setError(failure.message); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; controller.abort(); };
  }, [filters, page, revision]);

  const reload = () => setRevision((value) => value + 1);
  const search = (event) => {
    event.preventDefault();
    setPage(0); setFilters({ ...draft, trackingNumber: draft.trackingNumber.trim() });
  };
  const reset = () => { setDraft(emptyFilters); setFilters(emptyFilters); setPage(0); };
  const filtered = !!filters.trackingNumber || !!filters.status;
  const columns = [
    { key: 'trackingNumber', header: 'Tracking номер', render: (row) =>
      <Link className={styles.link} to={'/shipments/' + row.id}>{row.trackingNumber}</Link> },
    { key: 'recipientName', header: 'Получател' },
    { key: 'status', header: 'Статус', render: (row) => <StatusBadge status={row.status} /> },
    { key: 'weightKg', header: 'Тегло', render: (row) => Number(row.weightKg).toLocaleString('bg-BG', { maximumFractionDigits: 2 }) + ' kg' },
    { key: 'expectedDeliveryAt', header: 'Очаквана доставка', render: (row) => formatDateTime(row.expectedDeliveryAt) },
    { key: 'tripId', header: 'Курс', render: (row) => row.tripId == null ? 'Без курс'
      : <Link className={styles.link} to={'/trips/' + row.tripId}>Курс #{row.tripId}</Link> },
  ];

  return (
    <section>
      <div className={styles.heading}>
        <div><span className={styles.eyebrow}>УПРАВЛЕНИЕ</span><h1>Пратки</h1>
          <p>Всички регистрирани пратки, подредени от най-новите към най-старите.</p></div>
        <div className={styles.actions}>
          <Button variant="secondary" disabled={loading} onClick={reload}>Обнови</Button>
          <Link className={styles.createLink} to="/shipments/new">Нова пратка</Link>
        </div>
      </div>
      <form className={styles.filters} aria-label="Филтри за пратки" onSubmit={search}>
        <FormField label="Tracking номер" name="trackingNumber" type="search" maxLength={100}
          value={draft.trackingNumber} disabled={loading} placeholder="Цял номер или част от него"
          onChange={({ target }) => setDraft((current) => ({ ...current, trackingNumber: target.value }))} />
        <FormField as="select" label="Статус" name="status" value={draft.status} disabled={loading}
          onChange={({ target }) => setDraft((current) => ({ ...current, status: target.value }))}>
          <option value="">Всички статуси</option>
          {SHIPMENT_STATUS_SEQUENCE.map((status) => <option key={status} value={status}>{shipmentStatusLabel(status)}</option>)}
        </FormField>
        <div className={styles.actions}>
          <Button type="submit" disabled={loading}>Търси</Button>
          <Button variant="secondary" disabled={loading} onClick={reset}>Изчисти</Button>
        </div>
      </form>
      {!loading && !error && result && <p className={styles.total} role="status">
        {filtered ? 'Намерени пратки' : 'Общо пратки'}: {result.totalElements}
      </p>}
      <DataTable caption="Списък с пратки" columns={columns} rows={result?.content ?? []}
        loading={loading} error={error} onRetry={reload}
        emptyMessage={filtered ? 'Няма пратки по избраните филтри.' : 'Все още няма пратки. Създайте първата пратка.'} />
      {!error && result && <nav className={styles.pagination} aria-label="Страници с пратки">
        <Button variant="secondary" disabled={loading || page === 0} onClick={() => setPage((value) => value - 1)}>← Предишна</Button>
        <span>Страница {page + 1} от {Math.max(1, result.totalPages)}</span>
        <Button variant="secondary" disabled={loading || page + 1 >= result.totalPages} onClick={() => setPage((value) => value + 1)}>Следваща →</Button>
      </nav>}
    </section>
  );
}
