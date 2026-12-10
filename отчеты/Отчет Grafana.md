# Дашборды Task Tracker в Grafana

В Grafana используется источник VictoriaMetrics с типом Prometheus. Адрес внутри кластера:

`http://vm-single-victoria-metrics-single-server.monitoring.svc:8428`

Grafana сама ничего не собирает, только читает уже сохранённые ряды.

## Golden Signals

Дашборд собран по подходу Golden Signals: Traffics, Errors, Latency и Saturation.

| Панель | Метрика|
|---|---|
| Traffic | `rate(http_server_requests_seconds_count)` |
| Errors | `rate(http_server_requests_seconds_count)` со статусом 5xx |
| Latency p95 | 95-й перцентиль `http_server_requests_seconds_bucket` |
| Потоки Tomcat | `tomcat_threads_busy_threads` и `tomcat_threads_config_max_threads` |
| Пул HikariCP | `hikaricp_connections_active`, `hikaricp_connections_pending`, `hikaricp_connections_max` | 
| CPU процесса | `process_cpu_usage` |

Метрики выбраны так, чтобы по каждой из четырёх частей Golden Signals был один понятный сигнал, без лишних рядов.

**Traffic.** `http_server_requests_seconds_count` - это все HTTP-запросы приложения. Позволяет отслеживать реальную нагрузку, которую принимает сервис.

**Errors.** Тот же счётчик, но только со статусом 5xx. Это ошибки самого приложения, сразу видно, ломается ли сервис под этой нагрузкой.

**Latency.** Берётся 95-й перцентиль `http_server_requests_seconds_bucket`. p95 показывает время, в которое уложились почти все запросы.

**Saturation.** Оставлены только те пределы, из-за которых запросы начинают ждать:

• потоки Tomcat - сколько запросов сервер может обрабатывать сразу;

• пул HikariCP - сколько соединений с Postgres свободно; `pending` больше нуля значит, что пул уже кончился;

• `process_cpu_usage` - хватает ли процессора.

Отдельная панель SLA пробера считает долю минут, в которые `tracker-app` отвечал на сбор метрик (`up = 1`), за последние 6 часов.

![Снимок экрана от 2026-12-10 17-11-36.png](%D1%81%D0%BA%D1%80%D0%B8%D0%BD%D1%8B/grafana/%D0%A1%D0%BD%D0%B8%D0%BC%D0%BE%D0%BA%20%D1%8D%D0%BA%D1%80%D0%B0%D0%BD%D0%B0%20%D0%BE%D1%82%202026-12-10%2017-11-36.png)

## PostgreSQL Exporter

Второй дашборд - готовый PostgreSQL Exporter. Он импортирован в Grafana и смотрит в тот же источник VictoriaMetrics. Переменная Instance берётся из `pg_up` в namespace `task-tracker`, база -`tracker`.

Дашборд показывает состояние Postgres: версию, uptime контейнера, размер баз, попадания в shared buffers, занятость соединений, commit ratio, транзакции, изменения строк, блокировки.

![Снимок экрана от 2026-12-10 17-12-54.png](%D1%81%D0%BA%D1%80%D0%B8%D0%BD%D1%8B/grafana/%D0%A1%D0%BD%D0%B8%D0%BC%D0%BE%D0%BA%20%D1%8D%D0%BA%D1%80%D0%B0%D0%BD%D0%B0%20%D0%BE%D1%82%202026-12-10%2017-12-54.png)

![Снимок экрана от 2026-12-10 17-13-18.png](%D1%81%D0%BA%D1%80%D0%B8%D0%BD%D1%8B/grafana/%D0%A1%D0%BD%D0%B8%D0%BC%D0%BE%D0%BA%20%D1%8D%D0%BA%D1%80%D0%B0%D0%BD%D0%B0%20%D0%BE%D1%82%202026-12-10%2017-13-18.png)

![Снимок экрана от 2026-12-10 17-13-28.png](%D1%81%D0%BA%D1%80%D0%B8%D0%BD%D1%8B/grafana/%D0%A1%D0%BD%D0%B8%D0%BC%D0%BE%D0%BA%20%D1%8D%D0%BA%D1%80%D0%B0%D0%BD%D0%B0%20%D0%BE%D1%82%202026-12-10%2017-13-28.png)
