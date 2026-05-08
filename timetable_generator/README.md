# Timetable Generator

Spring Boot API plus a small React UI for generating three ranked timetables, applying absent-teacher substitutions, collecting lecture ratings, and calculating monthly payroll increments.

## Run

```powershell
.\mvnw.cmd spring-boot:run
```

Open `http://localhost:8080`.

## Main APIs

- `POST /api/v1/timetables/generate`
- `GET /api/v1/timetables/{id}`
- `POST /api/v1/substitutions/absent`
- `POST /api/v1/ratings/lecture`
- `GET /api/v1/ratings/monthly?monthKey=2026-04`
- `GET /api/v1/payroll/monthly?monthKey=2026-04`

The generator runs candidate creation in parallel and is configured for three candidates with a five-second timeout.
