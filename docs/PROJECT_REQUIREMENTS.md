# Изисквания към проекта

Екип от двама студенти.

## Покритие

| Изискване | Реализация |
|---|---|
| Поне 5 смислени Entity класа | Customer, Employee, Vehicle, Trip, Shipment и TrackingEvent са в основния бизнес поток; Location добавя данни за локация/автомобил. |
| Many-to-Many | Trip.employees и Employee.trips чрез trip_employees. |
| Many-to-One | Shipment.customer, Shipment.trip, Trip.vehicle и връзките на TrackingEvent. |
| Controller / Service / Repository / DTO / Mapper | Пакети по функционалност, с отделни слоеве за клиенти, пратки, курсове, служители и автомобили. |
| Смислена custom заявка с @Query | ShipmentRepository.findOverdueShipments, totalAssignedWeight и findOverCapacityTripIds. |
| Validation | Bean Validation върху request DTO-та и параметри, плюс бизнес проверки в services. |
| Глобална обработка на грешки | exception/GlobalExceptionHandler с @RestControllerAdvice и ProblemDetail отговори. |
| Swagger/OpenAPI | config/OpenApiConfiguration, Springdoc 3.1.1, @Tag/@Operation и описания на version полетата. |
| Автоматизирани тестове и integration бизнес сценарий | ShipmentCapacityIntegrationTests, ShipmentLoadingIntegrationTests, FleetStaffConcurrencyIntegrationTests и ApiContractIntegrationTests. |
| Бизнес логика отвъд CRUD | Резервиране на капацитет, конкурентни назначения, статуси и атомарно записване на история. |

Пътищата в таблицата са относителни към
`smart-shipment-tracking/src/main/java/com/smartshipment/`, а тестовете са в
`src/test/java/com/smartshipment/`.

## Резервиране на капацитет

Автомобилът има капацитет 100 kg. Към целевия курс вече има 20 kg, а две
различни пратки по 60 kg се пренасочват едновременно. Всяка поотделно би се
побрала; заедно биха довели до 140 kg.

Очакваният резултат е една успешна операция и един конфликт. В курса остават
80 kg. Отказаната пратка запазва стария курс и версията си. Тестът използва
отделни транзакции, синхронизирани с CyclicBarrier.

От backend директорията:

```powershell
.\mvnw.cmd "-Dtest=ShipmentCapacityIntegrationTests" test
```

Основните части на реализацията са:

1. Транзакционната граница в ShipmentAssignmentService.
2. Заключването на пратката, курсовете по възходящ ID и целевия автомобил.
3. Изчисляването на общото резервирано тегло.
4. Проверка на expectedVersion и връщане на 409.
5. Проверка след commit/rollback, че лимитът и старото назначение са запазени.

Атомарността на историята се проверява в
`ShipmentLoadingIntegrationTests.failureToPersistHistoryRollsBackShipmentStatusAndVersion`.

## Демонстрация на документацията и грешките

След стартиране на backend-а:

- `/swagger-ui/index.html` — разглеждане и изпълнение на заявки;
- `/v3/api-docs` — генерирана спецификация;
- `POST /api/shipments` с `{}` — 400 с имената на невалидните полета;
- `GET /api/shipments/999999999` — 404 в същия формат;
- назначение над капацитета или със стара версия — 409 без частична промяна.

`ApiContractIntegrationTests` проверява тези формати и наличието на всяка
production операция в OpenAPI. Тестовите fixture routes не са в спецификацията.

## Обхват и предаване

Таблицата описва основните изисквания за екип от двама. Допълнителните условия
са в първата презентация към курса. Ограниченията на lifecycle UI/HTTP потока
са описани в ARCHITECTURE.md. Основният бизнес сценарий за демонстрация е
конкурентното резервиране на капацитет.

За предаването до **16.01.2027** изпратете на преподавателя линка към GitHub/GitLab
и факултетните номера на двамата участници по посочения личен канал.
