import { useEffect, useRef, useState } from 'react';
import Button from '../ui/Button';
import FormField from '../ui/FormField';
import Modal from '../ui/Modal';
import styles from './Registry.module.css';

export default function RegistryForm({ id, config, onClose, onSaved, onReload }) {
  const editing = id != null;
  const [form, setForm] = useState(() => Object.fromEntries(config.fields.map((field) => [field.name, ''])));
  const [loading, setLoading] = useState(editing);
  const [loadError, setLoadError] = useState('');
  const [attempt, setAttempt] = useState(0);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [errors, setErrors] = useState({});
  const [missing, setMissing] = useState(false);
  const pending = useRef(false);
  const mounted = useRef(true);
  const firstField = useRef(null);

  useEffect(() => {
    mounted.current = true;
    return () => { mounted.current = false; };
  }, []);

  useEffect(() => {
    if (!editing) return undefined;
    let active = true;
    const controller = new AbortController();
    setLoading(true); setLoadError(''); setMissing(false);
    config.api.read(id, { signal: controller.signal })
      .then((record) => {
        if (active) setForm(Object.fromEntries(config.fields.map((field) => [field.name, String(record[field.name] ?? '')])));
      })
      .catch((failure) => {
        if (active && failure.name !== 'AbortError') {
          setLoadError(failure.status === 404 ? 'Записът е деактивиран или вече не съществува.' : failure.message);
          setMissing(failure.status === 404);
        }
      })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; controller.abort(); };
  }, [id, editing, config, attempt]);

  useEffect(() => { if (!loading && !loadError) firstField.current?.focus(); }, [loading, loadError]);

  const submit = async (event) => {
    event.preventDefault();
    if (pending.current || missing) return;
    const data = {};
    const invalid = {};
    for (const field of config.fields) {
      const value = form[field.name].trim();
      if (field.required && !value) invalid[field.name] = 'Полето е задължително.';
      if (field.type === 'number') {
        if (!/^\d+(\.\d{1,2})?$/.test(value) || Number(value) <= 0 || Number(value) > 9999999999.99) {
          invalid[field.name] = 'Въведете положително тегло с до 2 десетични знака.';
        }
        data[field.name] = Number(value);
      } else data[field.name] = value || null;
    }
    setErrors(invalid); setError('');
    if (Object.keys(invalid).length) return;
    pending.current = true; setSaving(true);
    try {
      const record = editing ? await config.api.update(id, data) : await config.api.create(data);
      if (mounted.current) onSaved(record, editing);
    } catch (failure) {
      if (mounted.current) {
        setMissing(failure.status === 404);
        setError(failure.status === 409 ? (editing ? config.updateConflict : config.createConflict)
          : failure.status === 404 ? 'Записът е деактивиран или вече не съществува. Обновете списъка.' : failure.message);
        if (failure.fieldErrors && !Array.isArray(failure.fieldErrors)) {
          setErrors(Object.fromEntries(Object.entries(failure.fieldErrors)
            .filter(([key, value]) => key in form && typeof value === 'string')));
        }
      }
    } finally {
      pending.current = false;
      if (mounted.current) setSaving(false);
    }
  };

  return <Modal open title={editing ? config.editTitle : config.newTitle}
    description="Полетата със * са задължителни."
    onClose={() => { if (!pending.current) onClose(); }} closeOnBackdrop={!saving}>
    {loading ? <p role="status">Зареждане…</p> : loadError ? <div role="alert" className={styles.error}>
      <p>{loadError}</p>
      {!missing && <Button variant="secondary" onClick={() => setAttempt((value) => value + 1)}>Опитай отново</Button>}
      <Button variant="ghost" onClick={onReload}>Обнови списъка</Button>
    </div> : <form onSubmit={submit} aria-label={config.formLabel}>
      {config.fields.map((field, index) => <FormField key={field.name} {...field}
        ref={index === 0 ? firstField : undefined} data-modal-initial-focus={index === 0 ? true : undefined}
        value={form[field.name]} disabled={saving || missing} error={errors[field.name]}
        onChange={({ target }) => {
          setForm((current) => ({ ...current, [target.name]: target.value }));
          setErrors((current) => ({ ...current, [target.name]: undefined })); setError('');
        }} />)}
      {error && <p role="alert" className={styles.error}>{error}</p>}
      <div className={styles.formActions}>
        {missing && <Button variant="secondary" onClick={onReload}>Обнови списъка</Button>}
        <Button variant="secondary" onClick={onClose} disabled={saving}>Отказ</Button>
        <Button type="submit" loading={saving} loadingText="Запазване…" disabled={missing}>
          {editing ? 'Запази промените' : config.createLabel}
        </Button>
      </div>
    </form>}
  </Modal>;
}
