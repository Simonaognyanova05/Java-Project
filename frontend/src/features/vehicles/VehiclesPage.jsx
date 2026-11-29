import RegistryPage from '../../components/management/RegistryPage';
import { getVehicles, getVehicle, createVehicle, updateVehicle, deactivateVehicle } from '../../services/vehicleApi';

const config = {
  title: 'Автопарк', description: 'Активни превозни средства, капацитет и данни за автомобилите.',
  caption: 'Активни превозни средства', newTitle: 'Нов автомобил', editTitle: 'Редакция на автомобил',
  formLabel: 'Данни за автомобила', createLabel: 'Създай автомобил',
  emptyMessage: 'Няма активни автомобили. Добавете първия автомобил.',
  created: 'Автомобилът е създаден.', deactivated: 'Автомобилът е деактивиран.',
  createConflict: 'Регистрационният номер вече се използва, включително от деактивиран автомобил.',
  updateConflict: 'Регистрационният номер вече се използва или капацитетът е по-малък от резервираното тегло в активен курс.',
  deactivateTitle: 'Деактивиране на автомобил',
  deactivateDescription: 'Автомобилът се премахва от активния автопарк. Историческите курсове и записи се запазват.',
  deactivateConflict: 'Автомобилът има недоставени пратки. Първо сменете автомобила на съответните курсове.',
  rowLabel: (row) => 'автомобил #' + row.id,
  displayName: (row) => row.registrationNumber,
  api: { list: getVehicles, read: getVehicle, create: createVehicle, update: updateVehicle, deactivate: deactivateVehicle },
  columns: [
    { key: 'id', header: 'ID' },
    { key: 'registrationNumber', header: 'Регистрационен номер', render: (row) => <strong>{row.registrationNumber}</strong> },
    { key: 'vehicle', header: 'Марка / модел', render: (row) => [row.make, row.model].filter(Boolean).join(' ') || '—' },
    { key: 'vehicleType', header: 'Тип' },
    { key: 'capacityKg', header: 'Капацитет', render: (row) => Number(row.capacityKg).toLocaleString('bg-BG', { maximumFractionDigits: 2 }) + ' kg' },
  ],
  fields: [
    { name: 'registrationNumber', label: 'Регистрационен номер', required: true, maxLength: 30 },
    { name: 'capacityKg', label: 'Капацитет (kg)', type: 'number', required: true, min: '0.01', max: '9999999999.99', step: '0.01' },
    { name: 'make', label: 'Марка', maxLength: 80 },
    { name: 'model', label: 'Модел', maxLength: 80 },
    { name: 'vehicleType', label: 'Тип', maxLength: 40, hint: 'Например бус, камион или микробус.' },
  ],
};

export default function VehiclesPage() {
  return <RegistryPage config={config} />;
}
