# Матрица доступа MedAnalytics (`docs/security/access-matrix.md`)

**Версия контракта:** `api/openapi.yaml` (MedAnalytics `v1.0.0 — MVP`) **Роли системы:**

* **Anon** — неаутентифицированный запрос (без JWT)
* **DOCTOR** — врач (работа со сменами, записями, шаблонами, своей статистикой и чатом)
* **STATISTICIAN** — статистик (пациенты, исследования, статистика отделений, отчёты по отделениям, чат)
* **ADMIN** — администратор (пользователи, отделения, справочники, журнал аудита, отчёты по отделениям)

**Правило ответов:**

* Запрос без токена или с невалидным/отозванным токеном к защищённой операции → **`401 Unauthorized`**
* Операция не предназначена для роли пользователя → **`403 Forbidden`**
* Обращение к чужому объекту по идентификатору (IDOR / BOLA) → **`403 Forbidden`** или **`404 Not Found`** (в MedAnalytics по контроллерам и `WorkloadService`/`LabService` — проверка владельца/роли на сервере)

| Операция (`api/openapi.yaml` / контроллеры) | Anon | DOCTOR | STATISTICIAN | ADMIN | Тест (`access.postman_collection.json` / автотест) |
| --- | :---: | :---: | :---: | :---: | --- |
| `POST /api/v1/auth/login` | да | да | да | да | `Auth: login admin/doctorA/doctorB/stat` |
| `POST /api/v1/auth/register` | да | да | да | да | `Auth: register` (ручная проверка) |
| `POST /api/v1/auth/verify-email` | да | да | да | да | `Auth: verify-email` (ручная проверка) |
| `POST /api/v1/auth/resend-verification` | да | да | да | да | `Auth: resend-verification` (ручная проверка) |
| `GET /api/v1/auth/me` | нет (401) | да | да | да | `NoToken: GET /auth/me (401)` |
| `POST /api/v1/auth/logout` | нет (401) | да | да | да | `NoToken: POST /auth/logout (401)` |
| `GET /api/v1/users/me` | нет (401) | только свои | только свои | только свои | `NoToken: GET /users/me (401)` |
| `PUT /api/v1/users/me` | нет (401) | только свои | только свои | только свои | `NoToken: PUT /users/me (401)` |
| `PUT /api/v1/users/me/language` | нет (401) | только свои | только свои | только свои | `Account: PUT /users/me/language` |
| `POST /api/v1/users/me/avatar` | нет (401) | только свои | только свои | только свои | `Account: avatar upload limit` |
| `GET /api/v1/users/{id}/avatar` | нет (401) | да | да | да | `NoToken: GET /users/{id}/avatar (401)` |
| `DELETE /api/v1/users/me/avatar` | нет (401) | только свои | только свои | только свои | `Account: delete avatar` |
| `GET /api/v1/users` | нет (401) | нет (403) | нет (403) | да | `RBAC: doctor GET /users (403)` |
| `POST /api/v1/users` | нет (401) | нет (403) | нет (403) | да | `RBAC: doctor POST /users (403)` |
| `GET /api/v1/users/{id}` | нет (401) | нет (403) | нет (403) | да | `RBAC: doctor GET /users/{id} (403)` |
| `PUT /api/v1/users/{id}` | нет (401) | нет (403) | нет (403) | да | `RBAC: doctor PUT /users/{id} (403)` |
| `DELETE /api/v1/users/{id}` | нет (401) | нет (403) | нет (403) | да | `RBAC: doctor DELETE /users/{id} (403)` |
| `PUT /api/v1/users/{id}/password` | нет (401) | нет (403) | нет (403) | да | `RBAC: stat PUT /users/{id}/password (403)` |
| `GET /api/v1/catalog` | нет (401) | да | да | да | `NoToken: GET /catalog (401)` |
| `POST /api/v1/catalog` | нет (401) | нет (403) | нет (403) | да | `RBAC: doctor POST /catalog (403)` |
| `PUT /api/v1/catalog/{id}` | нет (401) | нет (403) | нет (403) | да | `RBAC: doctor PUT /catalog/{id} (403)` |
| `GET /api/v1/shifts` | нет (401) | только свои | нет (403) | нет (403) | `RBAC: stat GET /shifts (403)` |
| `POST /api/v1/shifts` | нет (401) | только свои | нет (403) | нет (403) | `Shift: doctorA create shift (201)` |
| `POST /api/v1/shifts/{id}/close` | нет (401) | только свои | нет (403) | нет (403) | `IDOR: doctorB close shiftA (403/404)` |
| `GET /api/v1/shifts/{id}/entries` | нет (401) | только свои | нет (403) | нет (403) | `IDOR: doctorB read shiftA entries (403/404)` |
| `POST /api/v1/shifts/{id}/entries` | нет (401) | только свои | нет (403) | нет (403) | `IDOR: doctorB add entry to shiftA (403/404)` |
| `PUT /api/v1/entries/{id}` | нет (401) | только свои | нет (403) | нет (403) | `IDOR: doctorB update entryA (403/404)` |
| `DELETE /api/v1/entries/{id}` | нет (401) | только свои | нет (403) | нет (403) | `IDOR: doctorB delete entryA (403/404)` |
| `GET /api/v1/ward-statistics` | нет (401) | нет (403) | да | да | `RBAC: doctor GET /ward-statistics (403)` |
| `POST /api/v1/ward-statistics` | нет (401) | нет (403) | да | нет (403) | `RBAC: admin POST /ward-statistics (403)` |
| `PUT /api/v1/ward-statistics/{id}` | нет (401) | нет (403) | да | нет (403) | `RBAC: doctor PUT /ward-statistics/{id} (403)` |
| `GET /api/v1/reports/daily` | нет (401) | только свои | нет (403) | нет (403) | `RBAC: stat GET /reports/daily (403)` |
| `GET /api/v1/reports/daily/export` | нет (401) | только свои | нет (403) | нет (403) | `NoToken: GET /reports/daily/export (401)` |
| `GET /api/v1/reports/ward` | нет (401) | нет (403) | да | да | `RBAC: doctor GET /reports/ward (403)` |
| `GET /api/v1/reports/ward/export` | нет (401) | нет (403) | да | да | `NoToken: GET /reports/ward/export (401)` |
| `GET /api/v1/audit` | нет (401) | нет (403) | нет (403) | да | `RBAC: doctor GET /audit (403)` |
| `GET /api/v1/chat/users` | нет (401) | да | да | да | `NoToken: GET /chat/users (401)` |
| `GET /api/v1/search`, `/authors` | нет (401) | да | да | да | `NoToken: GET /search (401)` |
| `GET /api/v1/lab/departments` | нет (401) | нет (403) | нет (403) | да | `RBAC: doctor GET /lab/departments (403)` |
| `POST /api/v1/lab/departments` | нет (401) | нет (403) | нет (403) | да | `RBAC: stat POST /lab/departments (403)` |
| `PUT /api/v1/lab/employees/{userId}/department` | нет (401) | нет (403) | нет (403) | да | `RBAC: doctor PUT employee dept (403)` |
| `GET /api/v1/lab/items` | нет (401) | да | нет (403) | да | `RBAC: stat GET /lab/items (403)` |
| `POST /api/v1/lab/items` | нет (401) | нет (403) | нет (403) | да | `RBAC: doctor POST /lab/items (403)` |
| `PUT /api/v1/lab/items/{id}/active` | нет (401) | нет (403) | нет (403) | да | `RBAC: doctor PUT /lab/items/{id}/active (403)` |
| `GET /api/v1/lab/templates` | нет (401) | да | да | нет (403) | `RBAC: admin GET /lab/templates (403)` |
| `POST /api/v1/lab/templates` | нет (401) | да | нет (403) | нет (403) | `RBAC: stat POST /lab/templates (403)` |
| `PUT /api/v1/lab/templates/{id}` | нет (401) | только свои | нет (403) | нет (403) | `IDOR: doctorB update templateA (403/404)` |
| `DELETE /api/v1/lab/templates/{id}` | нет (401) | только свои | нет (403) | нет (403) | `IDOR: doctorB delete templateA (403/404)` |
| `GET /api/v1/lab/patients` | нет (401) | нет (403) | да | нет (403) | `RBAC: doctor GET /lab/patients (403)` |
| `POST /api/v1/lab/patients` | нет (401) | нет (403) | да | нет (403) | `RBAC: doctor POST /lab/patients (403)` |
| `GET /api/v1/lab/studies` | нет (401) | нет (403) | да | нет (403) | `RBAC: doctor GET /lab/studies (403)` |
| `GET /api/v1/lab/studies/{id}` | нет (401) | нет (403) | да | нет (403) | `RBAC: doctor GET /lab/studies/{id} (403)` |
| `POST /api/v1/lab/studies` | нет (401) | нет (403) | да | нет (403) | `RBAC: doctor POST /lab/studies (403)` |
| `POST /api/v1/lab/studies/{id}/complete` | нет (401) | нет (403) | да | нет (403) | `RBAC: doctor POST complete study (403)` |
| `GET /api/v1/lab/statistics` | нет (401) | да | да | да | `NoToken: GET /lab/statistics (401)` |
| `POST /api/v1/client-logs` | нет (401) | да | да | да | `NoToken: POST /client-logs (401)` |