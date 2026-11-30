import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { getPublicTracking } from '../../services/trackingApi';
import { SHIPMENT_STATUS_SEQUENCE, shipmentStatusLabel } from '../../constants/shipmentStatuses';
import StatusBadge from '../../components/StatusBadge';
import Button from '../../components/ui/Button';
import { formatDateTime, userTimeZone } from '../../utils/dateFormat';
import styles from './PublicTrackingPage.module.css';

const statusDescriptions = {
  CREATED: 'Пратката е регистрирана. Очаква се да бъде приета за обработка.',
  ACCEPTED: 'Пратката е приета и се подготвя за транспорт.',
  LOADED: 'Пратката е натоварена и е готова за отпътуване.',
  IN_TRANSIT: 'Пратката пътува към своята дестинация.',
  DELIVERED: 'Пратката е доставена.',
};

export default function PublicTrackingPage() {
  const { trackingNumber = '' } = useParams();
  const navigate = useNavigate();
  const [number, setNumber] = useState(trackingNumber);
  const [shipment, setShipment] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [refresh, setRefresh] = useState(0);

  useEffect(() => {
    document.title = 'Проследяване на пратка · Smart Shipment Tracking';
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    setNumber(trackingNumber);
    setShipment(null);
    setError('');
    setLoading(false);
    if (!trackingNumber) return () => controller.abort();
    if (!trackingNumber.trim() || trackingNumber.length > 36) {
      setError('Невалиден tracking номер. Проверете номера и опитайте отново.');
      return () => controller.abort();
    }

    setLoading(true);
    getPublicTracking(trackingNumber, { signal: controller.signal })
      .then((result) => { if (!controller.signal.aborted) setShipment(result); })
      .catch((requestError) => {
        if (controller.signal.aborted) return;
        setError(requestError.status === 404
          ? 'Не е намерена пратка с този tracking номер. Проверете номера и опитайте отново.'
          : 'Проследяването временно не е достъпно. Опитайте отново след малко.');
      })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [trackingNumber, refresh]);

  const search = (event) => {
    event.preventDefault();
    const value = number.trim();
    if (!value) return;
    if (value === trackingNumber) setRefresh((current) => current + 1);
    else navigate(`/tracking/${encodeURIComponent(value)}`);
  };
  const currentStatusIndex = SHIPMENT_STATUS_SEQUENCE.indexOf(shipment?.status);

  return (
    <div className={styles.page}>
      <header className={styles.header}>
        <Link to="/tracking" className={styles.brand}>Smart Shipment <span>Tracking</span></Link>
        <span>Проследяване на пратки</span>
      </header>
      <main className={styles.main}>
        <div className={styles.heading}>
          <p className={styles.eyebrow}>ВАШАТА ПРАТКА</p>
          <h1>Вижте докъде е стигнала</h1>
          <p>Въведете tracking номера или сканирайте QR кода на пратката.</p>
        </div>
        <form className={styles.search} onSubmit={search}>
          <label htmlFor="tracking-number">Tracking номер</label>
          <div className={styles.searchControls}>
            <input id="tracking-number" value={number} onChange={(event) => setNumber(event.target.value)}
              placeholder="Въведете номера на пратката" required maxLength={36}
              autoComplete="off" autoCapitalize="none" spellCheck={false} />
            <Button type="submit" disabled={loading || !number.trim()}>Проследи</Button>
          </div>
        </form>

        {loading && <p className={styles.state} role="status">Зареждане на проследяването…</p>}
        {!loading && error && (
          <section className={styles.error} role="alert">
            <h2>Не можем да покажем пратката</h2>
            <p>{error}</p>
            <Button variant="secondary" onClick={() => setRefresh((current) => current + 1)}>Опитай отново</Button>
          </section>
        )}
        {!loading && shipment && (
          <>
            <section className={styles.card} aria-labelledby="tracking-status-title">
              <div className={styles.summary}>
                <div>
                  <p className={styles.eyebrow}>TRACKING НОМЕР</p>
                  <p className={styles.number}>{shipment.trackingNumber}</p>
                </div>
                <StatusBadge status={shipment.status} />
              </div>
              <h2 id="tracking-status-title">{shipmentStatusLabel(shipment.status)}</h2>
              <p className={styles.description}>{statusDescriptions[shipment.status]}</p>
              <ol className="shipmentProgress" aria-label="Етапи на доставката">
                {SHIPMENT_STATUS_SEQUENCE.map((status, index) => (
                  <li key={status} aria-current={index === currentStatusIndex ? 'step' : undefined}
                    className={index < currentStatusIndex ? 'isComplete' : index === currentStatusIndex ? 'isCurrent' : ''}>
                    <span aria-hidden="true">{index < currentStatusIndex ? '✓' : index + 1}</span>
                    <b>{shipmentStatusLabel(status)}</b>
                  </li>
                ))}
              </ol>
              <dl className={styles.dates}>
                <div><dt>Създадена на</dt><dd>{formatDateTime(shipment.createdAt)}</dd></div>
                <div><dt>Очаквана доставка</dt><dd>{formatDateTime(shipment.expectedDeliveryAt)}</dd></div>
              </dl>
            </section>
            <section className={styles.card} aria-labelledby="tracking-history-title">
              <div className={styles.historyHeading}>
                <h2 id="tracking-history-title">История на пратката</h2>
                <Button variant="secondary" onClick={() => setRefresh((current) => current + 1)}>Обнови</Button>
              </div>
              {shipment.history?.length ? (
                <ol className={styles.timeline}>
                  {shipment.history.map((event, index) => (
                    <li key={`${event.occurredAt}-${index}`}>
                      <strong>{shipmentStatusLabel(event.newStatus)}</strong>
                      <time dateTime={event.occurredAt}>{formatDateTime(event.occurredAt)}</time>
                    </li>
                  ))}
                </ol>
              ) : <p className={styles.description}>Все още няма събития в историята.</p>}
              <p className={styles.timeZone}>Часова зона: {userTimeZone}. За актуален статус натиснете „Обнови“.</p>
            </section>
          </>
        )}
      </main>
      <footer className={styles.footer}>Smart Shipment Tracking · Проследяване на вашата доставка</footer>
    </div>
  );
}
