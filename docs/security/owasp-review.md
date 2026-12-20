# Отчёт проверки безопасности по OWASP (`docs/security/owasp-review.md`)

## Шапка

* **Проект:** MedAnalytics (`MedAnalytics-back` + `MedAnalytics-front`)
* **Версия / ветка проверки:** `main` (подготовка к релизу `v1.0.0 — MVP`, заморозка `12.12`, выпуск `15.12`)
* **Дата статического анализа:** 20.12.2026 *(замените на фактическую дату прогона перед сдачей)*
* **Стенд проверки:** локальный Docker Compose (`compose.yaml`: `backend` + `db` + `frontend`)
* **Проверяли:** команда «ЧетыреПробела» *(укажите ФИО проверяющих)*
* **Редакции стандартов:** OWASP Top 10:2025, OWASP API Security Top 10:2023 *(мобильный клиент OWASP Mobile Top 10:2024 / MobSF не применим — см. ниже)*

## Итог

| Категория (OWASP Top 10:2025) | Результат | Открытых замечаний |
| --- | --- | :---: |
| A01 Нарушение контроля доступа | Требуется прогон автотестов (`access-tests`) | 0 (ожидает подтверждения) |
| A02 Небезопасная конфигурация | Требуется исправление | 3 (`SEC-03`, `SEC-04`, `SEC-05`) |
| A03 Сбои цепочки поставок | Требуется прогон Trivy / dependency check | 0 (ожидает скана) |
| A04 Криптографические сбои | Требуется исправление | 1 (`SEC-01`) |
| A05 Инъекции | Пройдено статически (нужна проверка `innerHTML` и ZAP) | 1 (`SEC-05` часть UI) |
| A06 Небезопасное проектирование | Требуется проверка бизнес-лимитов / race | 0 |
| A07 Сбои аутентификации | Требуется исправление | 2 (`SEC-02`, `SEC-07`) |
| A08 Сбои целостности ПО и данных | Требуется документирование / CI | 1 (`SEC-06`) |
| A09 Сбои журналирования и оповещения | Пройдено статически (нужен grep логов на `eyJ`) | 0 |
| A10 Ошибки обработки исключительных ситуаций | Пройдено | 0 |

## Подробная таблица (OWASP Top 10:2025)

| Категория | Где проявляется в MedAnalytics | Что проверено и как | Результат | Замечание / важность / задача |
| --- | --- | --- | --- | --- |
| **A01** Нарушение контроля доступа | Операции `/api/v1/shifts/{id}/*`, `/entries/{id}`, `/lab/templates/{id}`, `/users/{id}`, `/audit`, `/reports/*`, WebSocket `/ws/chat` | Статический анализ `@PreAuthorize` в `LabService`, `UserService`, `WorkloadService`, `WardService`, `CatalogService`, `ReportService`, `AuditService`, `ChatUserController`, `SearchController`. Матрица `docs/security/access-matrix.md` и коллекция `tests/security/access.postman_collection.json`. | Частично пройдено (нужен живой прогон `access-tests`) | Запустить `docker compose --profile test run --rm access-tests` и приложить вывод в `security-check.txt` |
| **A02** Небезопасная конфигурация | `compose.yaml`, `deploy/compose.yaml`, `application.yml`, `SecurityConfig.java`, заголовки веб-клиента | Проверка опубликованных портов (`db` 5432 не опубликован; `backend` 8080 опубликован), `CORS_ORIGINS` (задаётся через env, без `*`), `swagger-ui` (`permitAll()`), `spring.mail.servlet.multipart` (ошибка отступа YAML). | Не пройдено | **`SEC-03` (Среднее):** закрыть Swagger на стенде выпуска или ограничить ролью. **`SEC-04` (Среднее):** исправить отступ `spring.servlet.multipart` в `application.yml`. **`SEC-05` (Среднее):** настроить заголовки CSP, `X-Content-Type-Options`, `Referrer-Policy` в nginx фронтенда. |
| **A03** Сбои цепочки поставок | `pom.xml`, `Dockerfile` (`maven:3.9.9-eclipse-temurin-21`, `eclipse-temurin:21-jre-jammy`), `postgres:16` | Проверены базовые образы и зависимости в `pom.xml`. Прогон `trivy` и проверки зависимостей выполняется локально скриптом `scripts/security-check.sh`. | Ожидает сканирования | Запустить `trivy` и сохранить вывод в `docs/security/security-check.txt` |
| **A04** Криптографические сбои | Пароли, `JWT_SECRET`, `.env.example`, история Git | Проверены `TokenConfig.java` (`HmacSHA256`, минимум 32 байта, явный `MacAlgorithm.HS256`), `AuthService.java` (`PasswordEncoder`, `dummyHash`). В `.env.example` найден конкретный 64-hex `JWT_SECRET`. | Не пройдено | **`SEC-01` (Высокое):** заменить значение `JWT_SECRET` в `.env.example` на явный плейсхолдер (`replace-with-64-hex-secret`), убедиться в отсутствии секретов в Git через `gitleaks` из корня клона. |
| **A05** Инъекции | Репозитории JPA/PostgreSQL, поиск `/api/v1/search`, вывод пользовательского текста на клиенте | Поиск по backend на `createNativeQuery` / `JdbcTemplate` — небезопасной склейки SQL нет. На frontend (`account.js`, `app.js`, `chat.js`, `lab.js`) найдено использование `innerHTML` — требуется ручная проверка экранирования. | Частично пройдено | **`SEC-05` (Среднее):** проверить отсутствие неэкранированного пользовательского ввода в `innerHTML` на клиенте; при необходимости заменить на `textContent`. |
| **A06** Небезопасное проектирование | Бизнес-правила смен, записей, исследований, лимит аватара (2 МБ) | Проверка ограничений на сервере (`AccountService`, `WorkloadService`, `LabService`) и отступа `multipart` в `application.yml`. | Пройдено с оговоркой | Исправить `SEC-04` (лимит `2MB` / `3MB` на сервере) и проверить пересмотр модели угроз STRIDE из спринта 1. |
| **A07** Сбои аутентификации | `/api/v1/auth/login`, `/register`, `/verify-email`, `/resend-verification`, `/logout` | `TokenConfig.java` проверяет подпись `HS256`, `iss`, `exp`, `ver` (`tokenVersion`), `role`, `isActive`, `isEmailVerified`. `AuthService.login` использует `dummyHash` против timing-атак. Не найдено ограничения частоты запросов (rate limit) на вход. | Не пройдено | **`SEC-02` (Высокое):** добавить rate limiting на `/api/v1/auth/login` (429 после серии неверных попыток). **`SEC-07` (Низкое):** унифицировать ответ при неподтверждённом email, чтобы не раскрывать факт существования аккаунта; зафиксировать отсутствие refresh-токена (вместо него `tokenVersion` + TTL 30 мин). |
| **A08** Сбои целостности ПО и данных | Сборка образов, CI/CD | В репозитории отсутствует `.github/workflows/`. `Dockerfile` использует многоступенчатую сборку и непривилегированного пользователя `USER app`. | Требует фиксации | **`SEC-06` (Низкое):** добавить CI или зафиксировать в `README.md`, кто и из какого коммита собирает образы релиза, а также добавить `healthcheck` для `backend` в `compose.yaml`. |
| **A09** Сбои журналирования и оповещения | `AuditController`, `AuditService`, `GlobalExceptionHandler`, `RequestLoggingFilter` | В `GlobalExceptionHandler` при ошибках БД логируется только класс исключения без паролей/SQL; ведётся журнал аудита `AuditEvent`. После прогона сценариев нужно выполнить поиск `eyJ` и паролей в логах. | Пройдено статически | После прогона стенда выполнить `grep -E "eyJ" log/*` и подтвердить отсутствие токенов в логах. |
| **A10** Ошибки обработки исключительных ситуаций | `GlobalExceptionHandler`, `application.yml`, `SecurityConfig` | `server.error.include-message: never`, `server.error.include-stacktrace: never`. Все необработанные ошибки возвращают обобщённое `Внутренняя ошибка сервера` (500). Отказы авторизации возвращают JSON `401`/`403`. | Пройдено | — |

## Проверки API (OWASP API Security Top 10:2023)

| Риск API | Негативная проверка | Ожидаемый результат | Факт / статус |
| --- | --- | --- | --- |
| **API1** BOLA (IDOR) | `doctorB` читает/меняет/удаляет смену, запись и шаблон `doctorA` | `403` или `404` | В `access.postman_collection.json` (запустить на стенде) |
| **API2** Broken Authentication | Запрос без токена; с поддельной подписью; с `alg: none`; с отозванным после `logout` токеном | `401` | `TokenConfig.java` отклоняет всё кроме валидного `HS256` с актуальным `ver`; подтвердить тестом |
| **API3** Mass Assignment / лишние поля | Передать `"role": "ADMIN"` в теле запроса создания/обновления профиля | `400` или игнор | В `application.yml` включён `fail-on-unknown-properties: true` → `400` (хорошо) |
| **API4** Unrestricted Resource Consumption | `?size=100000`; загрузка аватара > 2 МБ; 20 неверных паролей за минуту | ограничение размера; `413`; `429` | **Не пройдено:** `SEC-02` (нет `429`), `SEC-04` (отступ `multipart` в YAML) |
| **API5** BFLA | `DOCTOR` вызывает `GET /api/v1/audit`, `POST /api/v1/users`, `GET /api/v1/lab/patients` | `403` | В `access.postman_collection.json` (запустить на стенде) |
| **API9** Improper Inventory Management | Проверка доступности `/swagger-ui.html` и `/v3/api-docs` на стенде выпуска | Закрыто или по роли | **Замечание `SEC-03`:** сейчас `permitAll()` |
| **API6, API7, API8, API10** | Не применимы / низкий риск | — | API6 (нет платежей/бонусов); API7 (сервер не запрашивает произвольные URL — SSRF нет); API8 (см. A02/CORS); API10 (нет интеграций со сторонними ненадёжными API) |

## Веб-клиент (раздел 2.5)

* **Хранение токенов:** в `MedAnalytics-front-main/api.js` используется `sessionStorage` → замечание **`SEC-05`** (зафиксировать в отчёте и приложить снимок вкладки Application DevTools).
* **CORS:** на сервере `SecurityConfig.java` читает список адресов из `CORS_ORIGINS` без `*` и без подстановки произвольного `Origin`.
* **Заголовки безопасности / CSP:** необходимо проверить/добавить в `nginx.conf` фронтенда (`Content-Security-Policy` с `frame-ancestors 'none'` и `connect-src`, `X-Content-Type-Options: nosniff`, `Referrer-Policy`).
* **Вывод пользовательского текста:** проверить все вызовы `innerHTML` в `account.js`, `app.js`, `chat.js`, `lab.js`.

## Мобильный клиент (OWASP Mobile Top 10:2024 / MobSF)

**Не применимо:** MedAnalytics — веб-приложение (HTML/SCSS/Vanilla JS), нативное мобильное приложение (Android/iOS/Flutter/React Native) отсутствует, сборки APK/AAB/IPA не выпускаются.

## Принятые риски и план исправлений

| ID | Важность | Описание | Статус / срок |
| --- | --- | --- | --- |
| `SEC-01` | Высокое | Пример `JWT_SECRET` в `.env.example` выглядит как реальный ключ | Исправить до `12.12` (PR в `main` / `release/1.0`, задача `security`) |
| `SEC-02` | Высокое | Отсутствует rate limiting на `POST /api/v1/auth/login` | Исправить до `12.12` или согласовать перенос в реестре рисков |
| `SEC-03` | Среднее | Swagger UI / `/v3/api-docs` открыты всем (`permitAll()`) | Закрыть через профиль `prod` / флаг конфигурации |
| `SEC-04` | Среднее | `servlet.multipart` в `application.yml` попал под `spring.mail` | Перенести на уровень `spring.servlet.multipart` |
| `SEC-05` | Среднее | JWT в `sessionStorage`; проверить CSP/заголовки в `nginx.conf` и `innerHTML` | Добавить заголовки, проверить экранирование; `sessionStorage` — задача / риск |
| `SEC-06` | Низкое | Нет CI-конвейера и `healthcheck` для `backend` в `compose.yaml` | Добавить `healthcheck`, локальный прогон `scripts/security-check.sh` |
| `SEC-07` | Низкое | Разные коды ответа (`401` vs `403`) для несуществующего и неподтверждённого email | Зафиксировать в бэклоге `security` |