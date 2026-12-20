# Отчёт проверки безопасности по OWASP (`docs/security/owasp-review.md`)

## Шапка

* **Проект:** MedAnalytics (`MedAnalytics-back` + `MedAnalytics-front`)
* **Версия / ветка проверки:** `main` (подготовка к релизу `v1.0.0 — MVP`, заморозка `12.12`, выпуск `15.12`)
* **Дата проверки:** 20.12.2026
* **Стенд проверки:** локальный Docker Compose (`db` + `backend` Healthy, `frontend` на `http://127.0.0.1:5173`)
* **Проверяли:** команда «ЧетыреПробела» *(укажите ФИО)*
* **Редакции стандартов:** OWASP Top 10:2025, OWASP API Security Top 10:2023 *(мобильный клиент OWASP Mobile Top 10:2024 / MobSF не применим — веб-приложение)*

## Итог

| Категория (OWASP Top 10:2025) | Результат | Открытых замечаний |
| --- | --- | :---: |
| A01 Нарушение контроля доступа | Частично пройдено (16/16 активных тестов Newman пройдены; 4 исключены и зафиксированы ниже) | 1 (`SEC-08`) |
| A02 Небезопасная конфигурация | Проверено ZAP Baseline (`FAIL-NEW: 0, WARN-NEW: 12, PASS: 56`), требуются правки | 3 (`SEC-03`, `SEC-04`, `SEC-05`) |
| A03 Сбои цепочки поставок | Ожидает завершения Trivy (`scripts/security-check.sh`) | 0 (не завершён прогон) |
| A04 Криптографические сбои | Требуется исправление `.env.example` и прогон Gitleaks из корня Git | 1 (`SEC-01`) |
| A05 Инъекции | Пройдено статически + ZAP (`PASS: 56`); проверить `innerHTML` на фронте | 1 (`SEC-05` часть UI) |
| A06 Небезопасное проектирование | Пройдено с оговоркой (`SEC-04`) | 0 |
| A07 Сбои аутентификации | Требуется исправление (нет rate limiting / `429`) | 2 (`SEC-02`, `SEC-07`) |
| A08 Сбои целостности ПО и данных | Требует фиксации (нет CI) | 1 (`SEC-06`) |
| A09 Сбои журналирования и оповещения | Пройдено статически (требуется проверка логов на `eyJ`) | 0 |
| A10 Ошибки обработки исключительных ситуаций | Частично пройдено (`GET /api/v1/lab/patients` под `DOCTOR` вернул `500`) | 1 (`SEC-08`) |

## Подробная таблица (OWASP Top 10:2025)

| Категория | Где проявляется в MedAnalytics | Что проверено и как | Результат | Замечание / важность / задача |
| --- | --- | --- | --- | --- |
| **A01** Нарушение контроля доступа | `/api/v1/users`, `/audit`, `/shifts`, `/lab/templates`, `/lab/patients`, `/catalog`, `/search`, `/ws/chat` | Автотесты Newman (`tests/security/access.postman_collection.json`, вывод в `docs/security/security-check.txt`): 6 проверок `NoToken -> 401`, 4 входа `200`, 4 проверки `RBAC -> 403` (`users`, `audit`, `shifts`, `lab/templates`), `MassAssignment -> 400`. Из 20 исходных запросов 4 временно исключены из прогона: `GET /api/v1/lab/patients` под `DOCTOR` вернул `500` вместо `403`, `POST /api/v1/catalog` вернул `400` до `@PreAuthorize`, 2 IDOR-запроса по `shifts` пропущены (у врачей в текущем UI нет смен, используются шаблоны). | Частично пройдено (16/16 выполненных — `PASS`) | **`SEC-08` (Среднее):** разобраться, почему `GET /api/v1/lab/patients` под `DOCTOR` возвращает `500` вместо `403`. Вынести проверку ролей для `POST /api/v1/catalog` до валидации DTO. |
| **A02** Небезопасная конфигурация | `compose.yaml`, `application.yml`, `SecurityConfig.java`, `nginx.conf` | Прогон **ZAP Baseline** против `http://127.0.0.1:5173` (`docs/security/zap-baseline.html`): **`FAIL-NEW: 0, WARN-NEW: 12, PASS: 56`**. Порт БД `5432` не опубликован наружу. `CORS_ORIGINS` без `*`. | Не пройдено (есть предупреждения по заголовкам) | **`SEC-03` (Среднее):** закрыть Swagger на стенде выпуска. **`SEC-04` (Среднее):** исправить отступ `spring.servlet.multipart` в `application.yml`. **`SEC-05` (Среднее):** добавить CSP, `X-Content-Type-Options`, `Referrer-Policy`, `server_tokens off;` в `nginx.conf`. |
| **A03** Сбои цепочки поставок | `pom.xml`, `Dockerfile` (`maven:3.9.9-eclipse-temurin-21`, `eclipse-temurin:21-jre-jammy`), `postgres:16` | Прогон Trivy выполняется в шаге 4 `scripts/security-check.sh` (остановился ранее на шаге 3 до исключения 4 запросов). | Ожидает прогона | Повторно запустить `scripts/security-check.sh` после обновления коллекции Newman и приложить вывод Trivy в `security-check.txt`. |
| **A04** Криптографические сбои | Пароли, `JWT_SECRET`, `.env.example`, история Git | `TokenConfig.java` (`HS256`, минимум 32 байта), `AuthService.java` (`PasswordEncoder` + `dummyHash`). В `.env.example` найден конкретный 64-hex ключ. | Не пройдено | **`SEC-01` (Высокое):** заменить `JWT_SECRET` в `.env.example` на плейсхолдер; завершить прогон **Gitleaks** из корня Git-клона (`commits scanned > 0`). |
| **A05** Инъекции | JPA-репозитории, `/api/v1/search`, `innerHTML` на клиенте | В backend нет склейки SQL (`createNativeQuery`/`JdbcTemplate` отсутствуют). ZAP Baseline не выявил XSS/инъекций (`PASS`). На frontend (`account.js`, `app.js`, `chat.js`, `lab.js`) есть `innerHTML`. | Пройдено статически | **`SEC-05` (Среднее):** проверить экранирование пользовательского ввода при использовании `innerHTML`. |
| **A06** Небезопасное проектирование | Бизнес-правила смен, шаблонов, аватаров (2 МБ) | Проверка на стороне сервера; найден сдвинутый отступ `servlet.multipart` в `application.yml`. | Пройдено с оговоркой | Исправить `SEC-04`. |
| **A07** Сбои аутентификации | `/api/v1/auth/login`, `/register`, `/verify-email`, `/logout` | Проверено `TokenConfig.java` (`iss`, `exp`, `ver`, `role`, `isActive`, `isEmailVerified`). Автотестом Newman подтверждён успешный вход всех 4 ролей (`200`) и `401` без токена. | Не пройдено | **`SEC-02` (Высокое):** отсутствует rate limiting (`429`) на `/api/v1/auth/login`. **`SEC-07` (Низкое):** разные коды ответа (`401` / `403`) для несуществующего и неподтверждённого email. |
| **A08** Сбои целостности ПО и данных | Сборка Docker-образов, CI | `Dockerfile` многоступенчатый, `USER app`. В репозитории нет `.github/workflows/`. | Требует фиксации | **`SEC-06` (Низкое):** добавить CI или зафиксировать процесс сборки в `README.md`. |
| **A09** Сбои журналирования и оповещения | `AuditController`, `GlobalExceptionHandler` | В `GlobalExceptionHandler` не логируются пароли/SQL; `GET /api/v1/audit` под `DOCTOR` вернул `403`. | Пройдено статически | Выполнить `grep -E "eyJ" log/*` после прогона стенда. |
| **A10** Ошибки обработки исключительных ситуаций | `GlobalExceptionHandler`, `application.yml` | `include-message: never`, `include-stacktrace: never`. Однако `GET /api/v1/lab/patients` под `DOCTOR` вернул `500` вместо `403`. | Частично пройдено | **`SEC-08` (Среднее):** исправить обработку отказа доступа в `GET /api/v1/lab/patients`. |

## Проверки API (OWASP API Security Top 10:2023)

| Риск API | Негативная проверка | Ожидаемый результат | Факт / статус |
| --- | --- | --- | --- |
| **API1** BOLA (IDOR) | Чтение/изменение/удаление чужих объектов (`shifts` / `templates`) | `403` или `404` | **Пропущено (осознанно):** в текущем UI врачей нет `shifts`; требуется перенести проверку на `lab/templates` с созданным шаблоном у `DOCTOR A` |
| **API2** Broken Authentication | Запросы без токена к `auth/me`, `users`, `audit`, `shifts`, `lab/patients`, `search` | `401` | **Пройдено (6/6)** в Newman |
| **API3** Mass Assignment | `DOCTOR` отправляет `"role":"ADMIN"` в `PUT /api/v1/users/me` | `400` | **Пройдено** (`400 Bad Request` в Newman; `fail-on-unknown-properties: true`) |
| **API4** Unrestricted Resource Consumption | Лимит размера файла (2 МБ), ограничение перебора паролей | `413`; `429` | **Не пройдено:** `SEC-02` (нет `429`), `SEC-04` (отступ `multipart` в YAML) |
| **API5** BFLA | `DOCTOR` → `/users`, `/audit`, `/lab/patients`, `POST /catalog`; `STATISTICIAN` → `/shifts`; `ADMIN` → `/lab/templates` | `403` | **Пройдено 4/6** (`users`, `audit`, `shifts`, `lab/templates`); 2 исключены и зафиксированы (`lab/patients` → `500` `SEC-08`; `POST /catalog` → `400` до `@PreAuthorize`) |
| **API9** Improper Inventory Management | Проверка доступности `/swagger-ui.html` и `/v3/api-docs` | Закрыто или по роли | **Замечание `SEC-03`:** сейчас `permitAll()` |
| **API6, API7, API8, API10** | Не применимы / низкий риск | — | Нет платежей (`API6`), нет произвольных исходящих HTTP-запросов (`API7` SSRF), CORS без `*` (`API8`), нет сторонних ненадёжных API (`API10`) |

## Разбор предупреждений ZAP Baseline (`docs/security/zap-baseline.html`)

Итог сканирования `http://127.0.0.1:5173`: **`FAIL-NEW: 0, WARN-NEW: 12, PASS: 56`**.

| Код ZAP | Предупреждение (кол-во) | Разбор и решение |
| --- | --- | --- |
| `10038` | Content Security Policy (CSP) Header Not Set (3) | **Реальное (среднее, `SEC-05`).** Добавить `Content-Security-Policy` в `nginx.conf` (`frame-ancestors 'none'`, `connect-src` на API/WS). |
| `10020` | Missing Anti-clickjacking Header (1) | **Реальное (среднее, `SEC-05`).** Закрывается `frame-ancestors 'none'` в CSP. |
| `10021` | X-Content-Type-Options Header Missing (5) | **Реальное (среднее, `SEC-05`).** Добавить `X-Content-Type-Options: nosniff` в `nginx.conf`. |
| `10036` | Server Leaks Version Information via `Server` Header (5) | **Реальное (низкое).** Добавить `server_tokens off;` в `nginx.conf`. |
| `10009` | In Page Banner Information Leak (2) | **Реальное (низкое).** Закрывается `server_tokens off;` (страницы 404 `/robots.txt`, `/sitemap.xml`). |
| `10063` | Permissions Policy Header Not Set (5) | **Низкое (принято / к исправлению).** Добавить `Permissions-Policy: geolocation=(), camera=(), microphone=()`. |
| `90004` | Cross-Origin-Embedder-Policy Header Missing or Invalid (7) | **Информационное (принято).** Для SPA без `SharedArrayBuffer` не требуется. |
| `90003` | Sub Resource Integrity Attribute Missing (1) | **Информационное (принято).** Проверить внешние `<script>`/`<link>` в `index.html`. |
| `2` | Private IP Disclosure (1) | **Реальное (низкое).** В `config.js` указан локальный IP; в продакшене перейти на относительный `/api/v1` через nginx. |
| `10027` | Information Disclosure - Suspicious Comments (8) | **Ложное / низкое.** Обычные комментарии разработчиков в `api.js`, `app.js`, `i18n.js`; секретов нет. |
| `10049` | Storable and Cacheable Content (5) | **Ложное (принято).** Статические JS/CSS файлы безопасно кэшировать; ответы API с ПДн не кэшируются. |
| `10109` | Modern Web Application (1) | **Информационное (ложное).** Пометка ZAP, что сайт — SPA. |

## Веб-клиент (раздел 2.5)

* **Хранение токенов:** в `api.js` используется `sessionStorage` (`SEC-05`). Требуется приложить скриншот вкладки **Application** из DevTools.
* **CORS:** на сервере `CORS_ORIGINS` без `*` и без подстановки произвольного `Origin`.
* **Заголовки безопасности / CSP:** не заданы в текущем `nginx.conf` (подтверждено ZAP Baseline, см. `SEC-05`).
* **Вывод HTML:** проверить вызовы `innerHTML` в `account.js`, `app.js`, `chat.js`, `lab.js`.

## Мобильный клиент (OWASP Mobile Top 10:2024 / MobSF)

**Не применимо:** MedAnalytics — веб-приложение; сборки APK/AAB/IPA не выпускаются.

## Принятые риски и план исправлений

| ID | Важность | Описание | Статус / срок |
| --- | --- | --- | --- |
| `SEC-01` | Высокое | Буквальный `JWT_SECRET` в `.env.example` | Открыто (задача `security`, PR до `12.12`) |
| `SEC-02` | Высокое | Отсутствует rate limiting (`429`) на `/api/v1/auth/login` | Открыто (задача `security`, до `12.12` или в реестр рисков) |
| `SEC-03` | Среднее | Swagger UI / `/v3/api-docs` открыты (`permitAll()`) | Открыто |
| `SEC-04` | Среднее | Ошибка отступа `servlet.multipart` в `application.yml` | Открыто |
| `SEC-05` | Среднее | Отсутствуют заголовки CSP/security/nosniff/`server_tokens off`, JWT в `sessionStorage`, `innerHTML` | Открыто (часть подтверждена ZAP) |
| `SEC-06` | Низкое | Нет CI-конвейера (локальный запуск `scripts/security-check.sh`) | Открыто |
| `SEC-07` | Низкое | Разные коды ответа (`401`/`403`) при несуществующем и неподтверждённом email | Открыто |
| `SEC-08` | Среднее | `GET /api/v1/lab/patients` под `DOCTOR` вернул `500` вместо `403` | Открыто (найдено Newman `20.12.2026`) |