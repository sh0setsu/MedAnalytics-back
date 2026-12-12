# ADR-0001: Технологический стек

- Статус: принято (ретроспективная фиксация по текущей сборке)
- Дата решения: точная дата в архивах не зафиксирована; решение принято на начальном этапе проекта, дата требует подтверждения командой.
- Контекст: серверная часть приложения должна предоставлять REST API, работать с реляционными данными, обеспечивать аутентификацию и поддерживать миграции схемы.

## Решение

| Область | Технология | Подтверждение |
|---|---|---|
| Язык | Java 21 | `pom.xml`, `java.version` |
| Backend framework | Spring Boot 3.4.5 | parent в `pom.xml` |
| HTTP | Spring Web MVC | `spring-boot-starter-web` |
| Persistence | Spring Data JPA / Hibernate | `spring-boot-starter-data-jpa` |
| Security | Spring Security + OAuth2 Resource Server | зависимости в `pom.xml` |
| СУБД | PostgreSQL 16 | `compose.yaml` |
| Миграции | Flyway | `flyway-core`, `flyway-database-postgresql` |
| Сборка | Maven Wrapper / Maven | `mvnw`, `pom.xml` |
| API docs | springdoc-openapi 2.8.6 | `springdoc.version` |
| Тесты | Spring Boot Test, Spring Security Test | зависимости test scope |
| Coverage | JaCoCo 0.8.12 | Maven plugin |

Frontend: HTML, CSS, JavaScript без frontend framework; SCSS компилируется Sass (`sass` `^1.77.0` из `package.json`).

## Рассмотренные альтернативы

В исходниках и истории решения сравнительный анализ альтернатив не найден. Нельзя утверждать, что конкретные альтернативы формально рассматривались. Для завершения ADR команда должна добавить фактически обсуждавшиеся варианты и причины отказа. Возможные направления для фиксации (не считать подтверждёнными решениями): другой JVM framework, SQL-миграции без Flyway, другой SQL DBMS, frontend framework вместо нативного JS.

## Последствия

- Стек и версии привязаны к `pom.xml`, `package.json` и compose-файлу.
- Hibernate `ddl-auto: validate`; схема управляется Flyway.
- API-документация генерируется springdoc.
- При обновлении версий ADR и сборочные файлы должны обновляться согласованно.
