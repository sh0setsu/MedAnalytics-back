# MedAnalytics Backend

Backend REST API для приложения «МедАналитика»: управление пользователями, сменами и записями врачей, справочником услуг, статистикой отделений, отчётами, аудитом и лабораторными процессами. Реализован на Java и Spring Boot.

## Требования

- Java 21 (для локального запуска без контейнеров).
- Maven 3.9+ или Maven Wrapper (`./mvnw`).
- PostgreSQL 16.
- Docker Compose (для запуска БД и backend в контейнерах).

## Быстрый запуск через Docker Compose

1. Скопируйте `.env.example` в `.env` в каталоге `deploy/`.
2. Замените все демонстрационные секреты на собственные случайные значения.
3. Из корня репозитория выполните:

```bash
docker compose -f deploy/docker-compose.yml --env-file deploy/.env up --build
```

После старта backend слушает порт `8080`. PostgreSQL доступен внутри compose-сети, наружу порт БД не опубликован. Миграции Flyway применяются автоматически.

> На момент подготовки архива compose-файл называется `compose.yaml`, а `.env.example` расположен в корне. Их перенос в `deploy/` должен быть отдельным PR без изменения содержимого. До слияния этого PR используйте фактическую команду `docker compose up --build` из корня после создания `.env`.

## Локальный запуск

1. Создайте PostgreSQL 16 и базу `medanalytics`.
2. Настройте `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`, `CORS_ORIGINS`.
3. Запустите:

```bash
./mvnw spring-boot:run
```

## Проверка и документация

- [Оглавление документации](docs/README.md)
- [Описание API](api/openapi.yaml) — предварительная спецификация по текущим контроллерам; перед публикацией сверить с `/v3/api-docs.yaml`.
- [База данных](docs/database.md)
- [Развёртывание и сеть](docs/deployment.md)
- [ADR: технологический стек](docs/adr/ADR-0001-technology-stack.md)
- [ER-диаграмма](docs/uml/er.puml)
- [Диаграмма вариантов использования](docs/uml/use-case.puml)

Swagger UI: `/swagger-ui.html`; OpenAPI JSON/YAML по стандартным адресам springdoc, если включены соответствующие endpoints.

## Разработка

Сборка и тесты:

```bash
./mvnw clean verify
```

Правила работы команды: [CONTRIBUTING.md](CONTRIBUTING.md).
