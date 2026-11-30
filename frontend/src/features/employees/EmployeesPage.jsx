import { Link } from 'react-router-dom';
import RegistryPage from '../../components/management/RegistryPage';
import styles from '../../components/management/Registry.module.css';
import { getEmployees, getEmployee, createEmployee, updateEmployee, deactivateEmployee } from '../../services/employeeApi';

const config = {
  title: 'Екипаж', description: 'Активни служители, контактни данни и назначения към курсове.',
  caption: 'Активни служители', newTitle: 'Нов служител', editTitle: 'Редакция на служител',
  formLabel: 'Данни за служителя', createLabel: 'Създай служител',
  emptyMessage: 'Няма активни служители. Добавете първия служител.',
  created: 'Служителят е създаден.', deactivated: 'Служителят е деактивиран.',
  createConflict: 'Служебният номер или имейлът вече се използва, включително от деактивиран служител.',
  updateConflict: 'Служебният номер или имейлът вече се използва от друг служител.',
  deactivateTitle: 'Деактивиране на служител',
  deactivateDescription: 'Служителят се премахва от активния списък. Историята и връзките с приключили курсове се запазват.',
  deactivateConflict: 'Служителят е в екипажа на активен курс. Първо го премахнете от активните курсове чрез техните детайли.',
  rowLabel: (row) => 'служител #' + row.id,
  displayName: (row) => row.firstName + ' ' + row.lastName + ' (' + row.employeeNumber + ')',
  api: { list: getEmployees, read: getEmployee, create: createEmployee, update: updateEmployee, deactivate: deactivateEmployee },
  columns: [
    { key: 'id', header: 'ID' },
    { key: 'name', header: 'Служител', render: (row) => <strong>{row.firstName} {row.lastName}</strong> },
    { key: 'employeeNumber', header: 'Служебен номер' },
    { key: 'email', header: 'Имейл' },
    { key: 'phone', header: 'Телефон' },
    { key: 'trips', header: 'Активни курсове', render: (row) => row.tripIds?.length
      ? <span className={styles.tripLinks}>{row.tripIds.map((id) => <Link key={id} to={'/trips/' + id}>Курс #{id}</Link>)}</span>
      : 'Без активен курс' },
  ],
  fields: [
    { name: 'firstName', label: 'Име', required: true, maxLength: 80, autoComplete: 'given-name' },
    { name: 'lastName', label: 'Фамилия', required: true, maxLength: 80, autoComplete: 'family-name' },
    { name: 'employeeNumber', label: 'Служебен номер', required: true, maxLength: 30 },
    { name: 'email', label: 'Имейл', type: 'email', maxLength: 254, autoComplete: 'email', hint: 'Незадължително поле.' },
    { name: 'phone', label: 'Телефон', type: 'tel', maxLength: 30, autoComplete: 'tel' },
  ],
};

export default function EmployeesPage() {
  return <RegistryPage config={config} />;
}
