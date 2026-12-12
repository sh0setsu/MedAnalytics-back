# Развёртывание и сетевое взаимодействие

## 1. Компоненты

- Frontend: статические файлы HTML/CSS/JavaScript; локальный сервер `python3 -m http.server 5173`.
- Backend: Spring Boot, порт `8080`, адрес привязки `0.0.0.0`.
- База данных: PostgreSQL 16, порт `5432` внутри compose-сети.
- Дополнительный канал: WebSocket `/ws/chat`.

## 2. Локальный запуск

Frontend: `npm install && npm run build:css && npm run serve`. Backend: `./mvnw spring-boot:run` при доступной PostgreSQL и заданных переменных окружения.

## 3. Контейнерный запуск

В архиве backend есть `Dockerfile`, `compose.yaml` и `.env.example`. Compose запускает PostgreSQL и backend, ждёт healthcheck БД и подключает именованные тома для данных PostgreSQL, логов и output.

По заданию файлы нужно переместить отдельным PR:
- `compose.yaml` → `deploy/docker-compose.yml` (переименовать в рамках PR перемещения);
- `.env.example` → `deploy/.env.example`;
- `Dockerfile` оставить в корне backend.

Frontend Dockerfile и общий compose с frontend отсутствуют. Не считать контейнеризацию frontend выполненной.

## 4. Переменные окружения

Backend использует `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`, `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `CORS_ORIGINS`, `SERVER_PORT`, `REPORT_FONT`. `.env.example` содержит демонстрационные значения; перед использованием их необходимо заменить. Не коммитить файл `.env`.

## 5. HTTP и CORS

Frontend API-клиент строит базовый адрес из `config.js`: если `apiBase` не задан, использует текущий hostname на порту `8080`; API root — `/api/v1`. Backend разрешает origin из `CORS_ORIGINS` (по умолчанию `http://localhost:5173`). Для сети клиники укажите фактический origin frontend, включая схему и порт.

## 6. WebSocket

Backend регистрирует WebSocket endpoint `/ws/chat` и ограничивает разрешённые origin значением `app.cors.origins` (настраивается через `CORS_ORIGINS`). Frontend `config.js` в архиве содержит `chat.wsUrl: null`, то есть клиентская настройка WebSocket отключена по умолчанию. Точный протокол аутентификации и совместимость клиента с серверным handler необходимо отдельно проверить перед включением.

## 7. Проверка работоспособности и эксплуатация

- Backend: `./mvnw clean verify`.
- Frontend: `npm test`.
- Swagger UI: `/swagger-ui.html`.
- Логи backend сохраняются в `log/`; в compose подключён volume `app_logs`.
- Отдельный `GET /api/health` в исходниках не найден. Его необходимо реализовать и добавить в OpenAPI как отдельную задачу спринта 4–5.

### Схема сетевого взаимодействия

```text
Browser
  | HTTP :5173 (static files)
  | REST /api/v1/*  + optional WebSocket /ws/chat
  v
MedAnalytics Backend :8080
  |
  | JDBC :5432 (Docker internal network)
  v
PostgreSQL 16
```

Сетевые адреса, firewall/TLS, reverse proxy, DNS и production-хостинг в переданных файлах не описаны; их нужно заполнить по фактической инфраструктуре, не подменяя локальную схему производственной.
