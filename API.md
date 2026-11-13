# МедАналитика — описание API сервера

Базовый путь: `/api/v1`  
Формат: `application/json; charset=UTF-8` (кроме загрузки файла и экспорта отчётов).  
Авторизация: `Authorization: Bearer <accessToken>` (токен выдаёт `POST /auth/login`).  
Даты — ISO 8601: `2026-10-12` (дата), `2026-10-12T09:30:00` (дата-время учреждения), `2026-10-12T09:30:00Z` (момент времени в UTC).

> Статус реализации: **Пользователи (§3.2)** реализованы в коде и покрыты тестами. Остальные разделы — проектное решение для следующих спринтов. До внедрения JWT используется временная HTTP Basic-авторизация с теми же ролями.

## 1. Общие соглашения

### Роли и доступ

| Группа методов | DOCTOR | STATISTICIAN | ADMIN |
|---|:-:|:-:|:-:|
| Авторизация (`/auth/*`) | ✔ | ✔ | ✔ |
| Пользователи (`/users`) | — | — | ✔ |
| Справочники: чтение | ✔ | ✔ | ✔ |
| Справочники: изменение | — | — | ✔ |
| Пациенты, результаты, дашборды | ✔ | ✔ | — |
| Импорт файлов (`/imports`) | ✔ | ✔ | — |
| Отчёты и экспорт (`/reports`) | — | ✔ | — |
| Журнал аудита (`/audit`) | — | — | ✔ |

Принцип наименьших привилегий: администратор управляет доступом и справочниками, но не читает медицинские данные (US-05, конфиденциальность). Если заказчик решит иначе, меняется только матрица доступа, но не URL.  
Идентификатор пользователя берётся из JWT (`sub`), поэтому в запросах нет `userId`: нельзя выполнить действие от имени другого пользователя.

### Пагинация
Параметры: `page` (с 0), `size` (1–100, по умолчанию 20), `sort=поле,asc|desc`. Ответ:
```json
{
  "content": [ ],
  "page": 0,
  "size": 20,
  "totalElements": 134,
  "totalPages": 7
}
```

### Формат ошибки
```json
{
  "timestamp": "2026-10-12T09:30:00.123Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Ошибка валидации входных данных",
  "path": "/api/v1/users",
  "fieldErrors": [
    { "field": "username", "message": "размер должен находиться в диапазоне от 3 до 64" }
  ]
}
```
`fieldErrors` присутствует всегда (пустой массив, если ошибка не связана с полями).

| Код | Когда |
|---|---|
| 200 / 201 / 204 | успех / создано / успех без тела |
| 400 | ошибка валидации, некорректный JSON, неверные параметры |
| 401 | нет токена или он недействителен |
| 403 | роли недостаточно |
| 404 | объект не найден |
| 409 | дубликат (логин, уже созданное исследование) или конфликт версий |
| 413 | файл больше 20 МБ |
| 422 | файл не удалось разобрать (нет обязательных колонок) |

### Оптимистическая блокировка
Изменяемые сущности возвращают `version`. При `PUT` клиент отправляет полученное значение; если запись успели изменить, сервер вернёт `409`.

---

## 2. Авторизация

| Метод | URL | Назначение |
|---|---|---|
| POST | `/auth/login` | Вход |
| POST | `/auth/refresh` | Обновить пару токенов |
| POST | `/auth/logout` | Отозвать все токены пользователя |
| GET | `/auth/me` | Текущий пользователь |

**POST `/auth/login`**
```json
{ "username": "stat", "password": "stat123456" }
```
Ответ `200`:
```json
{
  "accessToken": "eyJhbGciOi...",
  "refreshToken": "eyJhbGciOi...",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "user": { "id": 3, "username": "stat", "fullName": "Тестовый Статистик", "role": "STATISTICIAN" }
}
```
Ошибки: `401` (неверная пара логин/пароль или пользователь деактивирован; сообщение одинаковое, чтобы не раскрывать, какой логин существует).

**POST `/auth/refresh`** — тело `{ "refreshToken": "..." }`, ответ как у login.  
**POST `/auth/logout`** — `204`. **GET `/auth/me`** — объект `UserResponse` (см. ниже).

Claims access-токена: `sub` (id пользователя), `role`, `exp`.

---

## 3. Пользователи (только ADMIN)

| Метод | URL | Назначение |
|---|---|---|
| POST | `/users` | Создать |
| GET | `/users?page=0&size=20` | Список |
| GET | `/users/{id}` | Получить |
| PUT | `/users/{id}` | Изменить |
| DELETE | `/users/{id}` | Деактивировать (`active=false`, запись остаётся) |
| PUT | `/users/{id}/password` | Установить новый пароль |

**POST `/users`** — запрос:
```json
{
  "username": "ivanov",
  "password": "Secret123",
  "fullName": "Иванов Иван Иванович",
  "email": "ivanov@clinic.by",
  "role": "DOCTOR"
}
```
| Поле | Правила |
|---|---|
| `username` | обязательно, 3–64 символа: латиница, цифры, `.` `_` `-`; регистронезависимо уникален |
| `password` | обязательно, 8–72 символа |
| `fullName` | обязательно, до 255 символов |
| `email` | необязательно, корректный адрес |
| `role` | обязательно: `DOCTOR`, `STATISTICIAN`, `ADMIN` |

Ответ `201` (`UserResponse`; пароль и хэш в ответах никогда не возвращаются):
```json
{
  "id": 5,
  "username": "ivanov",
  "fullName": "Иванов Иван Иванович",
  "email": "ivanov@clinic.by",
  "role": "DOCTOR",
  "active": true,
  "createdAt": "2026-10-12T09:30:00Z",
  "updatedAt": "2026-10-12T09:30:00Z",
  "version": 0
}
```
Ошибки: `400` валидация, `409` логин занят.

**PUT `/users/{id}`** — логин не меняется:
```json
{
  "fullName": "Иванов Иван Иванович",
  "email": "ivanov@clinic.by",
  "role": "STATISTICIAN",
  "active": true,
  "version": 0
}
```
Ответ `200` — `UserResponse` с новой `version`. Ошибки: `400`, `404`, `409` (устаревшая версия).

**PUT `/users/{id}/password`** — `{ "newPassword": "NewPass123" }` → `204`.  
**DELETE `/users/{id}`** → `204`. **GET `/users`** → `PageResponse<UserResponse>`.

---

## 4. Справочники

| Метод | URL | Доступ |
|---|---|---|
| GET | `/departments`, `/study-types`, `/analytes` (`?page&size&active=true`) | авторизованные |
| POST | `/departments`, `/study-types`, `/analytes` | ADMIN |
| PUT | `/departments/{id}`, `/study-types/{id}`, `/analytes/{id}` | ADMIN |
| GET | `/analytes/{id}/reference-ranges` | авторизованные |
| POST | `/analytes/{id}/reference-ranges` | ADMIN |
| PUT | `/reference-ranges/{id}` | ADMIN |

Удаления нет: вместо него `active=false`, чтобы не ломать исторические записи.

Отделение / тип исследования: `{ "name": "Кардиология", "active": true }`  
Показатель: `{ "name": "Глюкоза", "unit": "ммоль/л", "active": true }`  
Референсное значение (норма):
```json
{
  "sex": "M",
  "ageFrom": 18,
  "ageTo": 120,
  "minValue": 130,
  "maxValue": 170
}
```
`sex` — `M`, `F` или `null` (для любого пола); границы возраста и одна из границ нормы могут быть `null`. Ошибки: `409` (дубликат названия), `400` (`minValue > maxValue`).

---

## 5. Пациенты

| Метод | URL | Доступ |
|---|---|---|
| GET | `/patients?search=иван&page=0&size=20` | DOCTOR, STATISTICIAN |
| GET | `/patients/{id}` | DOCTOR, STATISTICIAN |
| GET | `/patients/{id}/timeline?analyteId=1&from=2026-01-01&to=2026-12-31` | DOCTOR, STATISTICIAN |

Пациенты создаются автоматически при импорте файла (по ФИО + дате рождения/коду, если они есть).

**GET `/patients/{id}/timeline`** (US-04 — график динамики с наложением нормы):
```json
{
  "patient": { "id": 7, "fullName": "Иванов Иван Иванович", "birthDate": "1980-05-14", "sex": "M" },
  "analyte": { "id": 1, "name": "Глюкоза", "unit": "ммоль/л" },
  "referenceRange": { "min": 3.9, "max": 5.5 },
  "points": [
    { "date": "2026-09-15T00:00:00", "value": 5.2, "status": "NORMAL" },
    { "date": "2026-09-22T00:00:00", "value": 7.8, "status": "HIGH" }
  ]
}
```
Ось X — `date`, ось Y — `value`; `referenceRange` подбирается по полу и возрасту пациента (если нормы нет — `null`).

---

## 6. Импорт файлов (US-01)

| Метод | URL | Назначение |
|---|---|---|
| POST | `/imports` | Загрузить файл (`multipart/form-data`, поле `file`) |
| GET | `/imports?page=0&size=20` | История импортов |
| GET | `/imports/{id}` | Результат импорта |
| GET | `/imports/{id}/errors?page=0&size=50` | Все ошибки по строкам |

Доступ: DOCTOR, STATISTICIAN. Файл `.csv` (разделитель `;` или `,`, UTF-8) или `.xlsx`, до 20 МБ. Первая строка — заголовок.

| № | Колонка | Обязательно | Пример |
|---|---|:-:|---|
| 1 | ФИО | ✔ | Иванов Иван Иванович |
| 2 | Дата исследования | ✔ | 15.09.2026 или 2026-09-15 |
| 3 | Тип исследования | — | Биохимия крови (по умолчанию «Общее исследование») |
| 4 | Показатель (тип анализа) | ✔ | Глюкоза |
| 5 | Значение | ✔ | 5,2 |
| 6 | Единица | — | ммоль/л |
| 7 | Отделение | — | Терапия |

Показатель, тип исследования и отделение сопоставляются со справочниками по названию без учёта регистра; неизвестные значения дают ошибку строки. Статус результата (`NORMAL`/`LOW`/`HIGH`) рассчитывается при импорте по референсным значениям.  
Строки с ошибками пропускаются, остальные загружаются; повторная загрузка того же файла дубликатов не создаёт.

Ответ `201` (до 10 000 строк обрабатывается синхронно, цель — менее 3 с):
```json
{
  "id": 12,
  "filename": "sample.csv",
  "format": "CSV",
  "status": "PARTIAL",
  "totalRows": 4,
  "importedRows": 3,
  "failedRows": 1,
  "createdAt": "2026-10-12T09:30:00Z",
  "finishedAt": "2026-10-12T09:30:01Z",
  "errors": [
    { "row": 3, "message": "неверный формат даты «32.13.2026» (ожидается ДД.ММ.ГГГГ)" }
  ]
}
```
`status`: `DONE` (все строки), `PARTIAL` (часть строк), `FAILED` (ни одной). В `errors` — первые 100 ошибок, остальные через `/imports/{id}/errors`.  
Ошибки: `400` (нет файла / не `.csv` и не `.xlsx`), `413`, `422` (нет обязательных колонок).

---

## 7. Результаты исследований и фильтрация (US-02)

| Метод | URL | Доступ |
|---|---|---|
| GET | `/results` | DOCTOR, STATISTICIAN |
| GET | `/results/critical` | DOCTOR, STATISTICIAN |

Параметры `/results` (все необязательные, комбинируются через И; цель — ответ менее 2 с):

| Параметр | Тип | Описание |
|---|---|---|
| `from`, `to` | date | период исследования (включительно) |
| `patient` | string | подстрока ФИО |
| `analyteId` | long (можно несколько: `analyteId=1&analyteId=2`) | показатель |
| `studyTypeId` | long (можно несколько) | тип исследования |
| `departmentId` | long (можно несколько) | отделение |
| `status` | `NORMAL`, `LOW`, `HIGH`, `ABNORMAL` | `ABNORMAL` = `LOW` или `HIGH` |
| `page`, `size`, `sort` | | по умолчанию `performedAt,desc` |

Элемент ответа:
```json
{
  "id": 101,
  "studyId": 55,
  "patient": { "id": 7, "fullName": "Иванов Иван Иванович" },
  "performedAt": "2026-09-22T00:00:00",
  "studyType": { "id": 3, "name": "Биохимия крови" },
  "department": { "id": 1, "name": "Терапия" },
  "analyte": { "id": 1, "name": "Глюкоза" },
  "value": 7.8,
  "unit": "ммоль/л",
  "status": "HIGH",
  "referenceRange": { "min": 3.9, "max": 5.5 }
}
```
Ответ — `PageResponse` из таких элементов. Клиент подсвечивает красным строки со `status != NORMAL`.  
`GET /results/critical?from&to&departmentId&page&size` — то же, но только `LOW`/`HIGH` (блок «Критические значения», US-07).

---

## 8. Дашборды (US-03)

Доступ: DOCTOR, STATISTICIAN. Общие параметры: `from`, `to`, `departmentId` (необязательно).

| Метод | URL | Виджет |
|---|---|---|
| GET | `/dashboard/kpi` | карточки KPI |
| GET | `/dashboard/workload?groupBy=day` | гистограмма загрузки (`day`/`week`/`month`) |
| GET | `/dashboard/study-types` | круговая диаграмма типов исследований |
| GET | `/dashboard/trend?analyteId=1&groupBy=week` | линейный график динамики показателя |

```json
// GET /dashboard/kpi
{ "totalStudies": 842, "totalResults": 3120, "patients": 410,
  "criticalResults": 187, "criticalShare": 0.06 }

// GET /dashboard/workload?groupBy=day
{ "groupBy": "day",
  "points": [ { "label": "2026-09-15", "count": 42 }, { "label": "2026-09-16", "count": 37 } ] }

// GET /dashboard/study-types
{ "items": [ { "studyType": "Биохимия крови", "count": 410, "share": 0.49 },
             { "studyType": "Общий анализ крови", "count": 432, "share": 0.51 } ] }

// GET /dashboard/trend?analyteId=1&groupBy=week
{ "analyte": { "id": 1, "name": "Глюкоза", "unit": "ммоль/л" },
  "points": [ { "label": "2026-W38", "avg": 5.4, "min": 4.1, "max": 7.8, "count": 120 } ] }
```
Для крупных объёмов агрегаты кэшируются, ключ кэша — набор параметров.

---

## 9. Отчёты и экспорт (US-06)

| Метод | URL | Доступ |
|---|---|---|
| GET | `/reports/summary?from=2026-09-01&to=2026-09-30&departmentId=1` | STATISTICIAN |
| GET | `/reports/summary/export?from=2026-09-01&to=2026-09-30&format=PDF` | STATISTICIAN |

`format` — `PDF` или `XLSX`. Экспорт возвращает файл (`Content-Type: application/pdf` или `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`, `Content-Disposition: attachment; filename="report-2026-09.pdf"`). PDF содержит заголовок, таблицу данных и графики в высоком разрешении.

JSON-вариант `/reports/summary`:
```json
{
  "period": { "from": "2026-09-01", "to": "2026-09-30" },
  "totals": { "studies": 842, "results": 3120, "critical": 187 },
  "byStudyType": [ { "name": "Биохимия крови", "count": 410, "critical": 90 } ],
  "byAnalyte": [ { "name": "Глюкоза", "count": 800, "critical": 60, "avg": 5.6 } ]
}
```

---

## 10. Журнал аудита (только ADMIN)

`GET /audit?page=0&size=20&userId=3&action=IMPORT&from=2026-09-01&to=2026-09-30`
```json
{
  "id": 981,
  "user": { "id": 3, "username": "stat" },
  "action": "IMPORT",
  "entityType": "import_job",
  "entityId": 12,
  "details": { "filename": "sample.csv", "imported": 3, "failed": 1 },
  "createdAt": "2026-10-12T09:30:01Z"
}
```
Действия: `LOGIN`, `LOGOUT`, `USER_CREATE`, `USER_UPDATE`, `USER_DEACTIVATE`, `PASSWORD_CHANGE`, `IMPORT`, `EXPORT`, `CATALOG_CHANGE`. Журнал только читается: изменение и удаление записей через API не предусмотрены.
