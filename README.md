# МедАналитика — Backend

## 1. Описание проекта

Backend платформы «МедАналитика» — серверная часть системы автоматической обработки и визуализации статистики врачебных исследований. Система должна объединять сведения из файлов CSV/XLSX в единый реестр, предоставлять данные для аналитических панелей и фильтрации, поддерживать формирование отчетов и разграничение доступа.

Основные функции согласно уставу проекта:
- импорт и валидация файлов `.csv` и `.xlsx`;
- работа с реестром медицинских исследований и карточками пациентов;
- предоставление данных для дашбордов и графиков;
- фильтрация по дате, типу анализа, отделению и другим параметрам;
- выявление и визуальное обозначение критических отклонений;
- экспорт сводных отчетов в PDF/Excel;
- ролевой доступ для врача, статистика и администратора.

## 2. Стек технологий

| Область | Технологии |
|---|---|
| Backend | Java, Spring Boot |
| База данных | PostgreSQL |
| API | REST/HTTP — предусмотрено планом проекта |
| Документация API | Swagger/OpenAPI — предусмотрено планом проекта |
| Тестирование | JUnit; Postman для проверки API |
| Логирование и качество | Logback, SonarQube |
| Развертывание | Docker |
| Контроль версий | Git |

## 3. Роли пользователей и варианты использования

### Врач
- просматривать результаты исследований и аналитические дашборды;
- фильтровать данные по доступным параметрам;
- просматривать отклонения показателей от референсных значений;
- использовать визуализации для поддержки клинических решений.

### Статистик
- импортировать файлы CSV/XLSX и проверять результат обработки;
- работать с реестром исследований;
- применять многопараметрические фильтры;
- формировать и экспортировать сводные отчеты.

### Администратор
- администрировать пользователей и назначать роли;
- обеспечивать настройку и доступность системы в рамках предоставленных полномочий.

## 4. Схема базы данных — ER-диаграмма


```mermaid
erDiagram
    USER ||--o{ IMPORT_JOB : запускает
    PATIENT ||--o{ STUDY : имеет
    STUDY_TYPE ||--o{ STUDY : классифицирует
    DEPARTMENT ||--o{ STUDY : относится_к
    STUDY ||--o{ RESULT : содержит
    ANALYTE ||--o{ RESULT : описывает
    ANALYTE ||--o{ REFERENCE_RANGE : имеет_референсы
    USER }o--|| ROLE : назначена

    USER {
        bigint id PK
        string username
        string password_hash
        bigint role_id FK
    }
    ROLE {
        bigint id PK
        string name
    }
    PATIENT {
        bigint id PK
        string external_code
    }
    STUDY {
        bigint id PK
        bigint patient_id FK
        bigint study_type_id FK
        bigint department_id FK
        datetime performed_at
    }
    STUDY_TYPE {
        bigint id PK
        string name
    }
    DEPARTMENT {
        bigint id PK
        string name
    }
    RESULT {
        bigint id PK
        bigint study_id FK
        bigint analyte_id FK
        decimal value
        string unit
        string status
    }
    ANALYTE {
        bigint id PK
        string name
        string unit
    }
    REFERENCE_RANGE {
        bigint id PK
        bigint analyte_id FK
        decimal min_value
        decimal max_value
    }
    IMPORT_JOB {
        bigint id PK
        bigint user_id FK
        string filename
        string status
        datetime created_at
    }
```