# Практика

Серверная часть медицинской информационной системы для одной амбулаторной клиники. Курсовой проект на Kotlin с монолитной архитектурой.

## Назначение

Система предназначена для ведения регистрационных сведений пациентов, расписания врачей, записи на приём и сохранения результатов посещений.

Предусмотрены три роли:

- Администратор — ведение пациентов и расписания, запись и отмена приёмов.
- Врач — просмотр своих приёмов, истории пациента и оформление результата.
- Пациент — самостоятельная запись на приём и управление своими записями.

## Технологии

Kotlin/JVM, Spring Boot, Spring MVC с сервисным слоем, Thymeleaf, Spring Security, Spring Data JPA, PostgreSQL, Flyway, Gradle Kotlin DSL и Docker Compose.

## Структура

```text
docs/                                      Спецификации и план работы
src/main/kotlin/ru/coursework/mis/
  access/                                  Учётные записи
  appointments/                            Расписание и записи на приём
  common/                                  Общие типы и обработка ошибок
  config/                                  Конфигурация приложения
  records/                                 Результаты приёмов
  registry/                                Пациенты и врачи
  security/                                Аутентификация и доступ
src/main/resources/
  db/migration/                            Миграции БД
  static/css/                              Стили
  templates/                               HTML-шаблоны
src/test/kotlin/ru/coursework/mis/          Автоматизированные проверки
report/
  assets/                                  Изображения и диаграммы отчёта
  tools/                                   Средства подготовки отчёта
```

Подготовлен каркас Spring Boot с конфигурацией сборки и контейнерного запуска. Готовность сервера проверяется через Actuator. Файлы `.gitkeep` сохраняют каталоги следующих этапов в Git.

## Сборка

Требуется Docker Desktop с Linux-контейнерами. Локальная установка Java и Gradle при этом не нужна.

```powershell
docker compose -p mis-staged --profile tools run --rm tools sh ./gradlew clean build --no-daemon
```

Wrapper закрепляет Gradle 8.14.3; проект использует Kotlin 2.2.21, Spring Boot 3.5.16 и JDK 21. При наличии JDK 21 можно выполнить `./gradlew clean build` непосредственно на машине.

## Запуск

Команды выполняются из корня этого репозитория. Для параллельного запуска с исходным проектом используется отдельное имя Compose и порт 8081:

```powershell
$env:APP_PORT = '8081'
docker compose -p mis-staged up --build -d --wait
docker compose -p mis-staged ps
```

Проверка готовности: http://localhost:8081/actuator/health — ожидается `{"status":"UP"}`.

Приложение и PostgreSQL запускаются отдельными контейнерами. БД использует именованный том проекта `mis-staged`. Dockerfile разделяет сборочную стадию с JDK 21 и запуск с JRE 21 от непривилегированного пользователя.

Остановка только этого окружения с сохранением данных:

```powershell
docker compose -p mis-staged down
```
