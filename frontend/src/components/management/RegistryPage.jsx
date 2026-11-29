import { useEffect, useRef, useState } from 'react';
import Button from '../ui/Button';
import DataTable from '../ui/DataTable';
import Modal from '../ui/Modal';
import RegistryForm from './RegistryForm';
import styles from './Registry.module.css';

export default function RegistryPage({ config }) {
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [revision, setRevision] = useState(0);
  const [editor, setEditor] = useState(null);
  const [deactivating, setDeactivating] = useState(null);
  const [deleteError, setDeleteError] = useState('');
  const [missing, setMissing] = useState(false);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState('');
  const pending = useRef(false);
  const mounted = useRef(true);
  const addButton = useRef(null);

  useEffect(() => { mounted.current = true; return () => { mounted.current = false; }; }, []);
  useEffect(() => {
    let active = true;
    const controller = new AbortController();
    setLoading(true); setError('');
    config.api.list({ signal: controller.signal })
      .then((data) => { if (active) setRows(data); })
      .catch((failure) => { if (active && failure.name !== 'AbortError') setError(failure.message); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; controller.abort(); };
  }, [config, revision]);

  const reload = () => { setEditor(null); setDeactivating(null); setRevision((value) => value + 1); };
  const deactivate = async () => {
    if (pending.current) return;
    pending.current = true; setBusy(true); setDeleteError('');
    const id = deactivating.id;
    try {
      await config.api.deactivate(id);
      if (mounted.current) {
        setRows((current) => current.filter((row) => row.id !== id));
        setDeactivating(null); setNotice(config.deactivated); addButton.current?.focus();
      }
    } catch (failure) {
      if (mounted.current) {
        setMissing(failure.status === 404);
        setDeleteError(failure.status === 409 ? config.deactivateConflict
          : failure.status === 404 ? 'Записът вече не е активен. Обновете списъка.' : failure.message);
      }
    } finally {
      pending.current = false;
      if (mounted.current) setBusy(false);
    }
  };

  const columns = [...config.columns, { key: 'actions', header: 'Действия', render: (row) =>
    <div className={styles.actions}>
      <Button variant="secondary" aria-label={'Редактирай ' + config.rowLabel(row)}
        onClick={() => { setNotice(''); setEditor({ id: row.id }); }}>Редактирай</Button>
      <Button variant="danger" aria-label={'Деактивирай ' + config.rowLabel(row)}
        onClick={() => { setNotice(''); setDeleteError(''); setMissing(false); setDeactivating(row); }}>Деактивирай</Button>
    </div> }];

  return <section>
    <div className={styles.heading}>
      <div><span className={styles.eyebrow}>УПРАВЛЕНИЕ</span><h1>{config.title}</h1><p>{config.description}</p></div>
      <div className={styles.actions}>
        <Button variant="secondary" onClick={reload} disabled={loading}>Обнови</Button>
        <Button ref={addButton} disabled={loading || !!error} onClick={() => { setNotice(''); setEditor({ id: null }); }}>{config.newTitle}</Button>
      </div>
    </div>
    {notice && <p role="status" className={styles.notice}>{notice}</p>}
    <DataTable caption={config.caption} rows={rows} columns={columns} loading={loading} error={error}
      onRetry={reload} emptyMessage={config.emptyMessage} />
    {editor && <RegistryForm key={editor.id ?? 'new'} id={editor.id} config={config}
      onClose={() => setEditor(null)} onReload={reload} onSaved={(record, editing) => {
        setRows((current) => editing ? current.map((row) => row.id === record.id ? record : row) : [...current, record]);
        setEditor(null); setNotice(editing ? 'Промените са запазени.' : config.created);
      }} />}
    {deactivating && <Modal open title={config.deactivateTitle}
      description={'Деактивиране: ' + config.displayName(deactivating)}
      onClose={() => { if (!pending.current) setDeactivating(null); }} closeOnBackdrop={!busy}
      footer={<>
        {missing && <Button variant="secondary" onClick={reload}>Обнови списъка</Button>}
        <Button variant="secondary" data-modal-initial-focus disabled={busy} onClick={() => setDeactivating(null)}>Отказ</Button>
        <Button variant="danger" onClick={deactivate} loading={busy} loadingText="Деактивиране…" disabled={missing}>Потвърди деактивацията</Button>
      </>}>
      <p>{config.deactivateDescription}</p>
      {deleteError && <p role="alert" className={styles.error}>{deleteError}</p>}
    </Modal>}
  </section>;
}
