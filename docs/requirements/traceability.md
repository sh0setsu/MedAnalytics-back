# Матрица трассируемости требований

Статус: начальная матрица по функциональности, подтверждаемой исходниками. Для полной трассируемости нужны утверждённые требования/Use Cases с идентификаторами.

| Функциональная область | Backend implementation | Frontend evidence | Tests/evidence | Статус |
|---|---|---|---|---|
| Авторизация | `AuthController`, `AuthService` | `api.js` login/me/logout | `UserServiceTest` не подтверждает полный auth-flow | Реализовано, покрытие проверить |
| Пользователи | `UserController`, `UserOperations` | `api.js` users* | `UserServiceTest` | Реализовано |
| Справочник услуг | `CatalogController`, `CatalogService` | `api.js` catalog* | тесты требуют проверки | Реализовано |
| Смены и записи врача | `WorkloadController`, `WorkloadService` | `api.js` shifts/entries | e2e scripts требуют проверки | Реализовано |
| Статистика отделений | `WardController`, `WardService` | `api.js` ward* | e2e scripts требуют проверки | Реализовано |
| Отчёты и экспорт | `ReportController`, `ReportService`, `ReportExporter` | `api.js` reports* | e2e scripts требуют проверки | Реализовано |
| Аудит | `AuditController`, `AuditService` | `api.js` audit | тесты требуют проверки | Реализовано |
| Лабораторный модуль | `LabController`, `LabService` | нет подтверждённого вызова в предоставленном `api.js` | тесты не найдены | Сервер есть; клиентская трассировка не подтверждена |
| Чат | `ChatUserController`, `ChatWebSocketHandler` | `chat.js`, `api.js` chat* | `e2e_chat.py` | Реализовано частично; контракт согласовать |
| Health endpoint | Не найден | не найден | не найден | Не реализовано |

Добавить строки с ID требований из утверждённого SRS/Use Cases, точными критериями приёмки, конкретными тест-кейсами и ссылками на PR.
