# SkillTrack Backend (Group 18) – Courses, Lessons & Notifications

Spring Boot backend for SkillTrack. This repository holds the **Courses and Lessons** and **Notifications** modules.
The database schema (12 Flyway migrations) lives in the separate `SkillTrack-Database-` repository and is **not copied here**.

## Tech stack

Java 25 · Spring Boot 4.2 · Spring Data JPA · Spring Security · Spring Validation · Spring WebMVC · PostgreSQL 16 · Flyway · Maven (wrapper included: `./mvnw`)

## Local setup

### 1. Get the database migrations

Clone the database repository **next to** this project and use the branch that holds the migrations:

```bash
git clone https://github.com/SkillTrack-Group18/SkillTrack-Database-.git
cd SkillTrack-Database-
git switch feature/db-migrations   # or the branch the team has merged them into
```

### 2. Start PostgreSQL 16 (Docker)

```bash
docker run --name skilltrack-db -e POSTGRES_PASSWORD='<your-local-password>' \
  -p 127.0.0.1:5432:5432 -v skilltrack-pgdata:/var/lib/postgresql/data -d postgres:16
docker exec skilltrack-db psql -U postgres -c "CREATE DATABASE skilltrack_dev;"
```

If port 5432 is already used on your machine (for example by a locally installed PostgreSQL),
use `-p 127.0.0.1:5433:5432` and put `5433` in the URL below.

Leave `skilltrack_dev` **empty**: Flyway creates the tables when the app starts.

### 3. Create `src/main/resources/application-dev.yml`

This file holds your local password and is ignored by Git. **Never commit it.**
Start from `application-dev.yml.example` in the database repository:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/skilltrack_dev
    username: postgres
    password: <your-local-password>
  jpa:
    hibernate:
      ddl-auto: validate        # Flyway owns the schema. Hibernate only checks it.
    open-in-view: false
  flyway:
    enabled: true
    # Read the migrations from your clone of SkillTrack-Database- (absolute path):
    locations: filesystem:/absolute/path/to/SkillTrack-Database-/src/main/resources/db/migration
```

### 4. Run the app once (applies the migrations)

```bash
SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run
```

The log should show `Successfully applied 12 migrations`, then `Started SkilltrackBackendApplication`.

### 5. Load the demo data (optional, recommended)

From the database repository folder:

```bash
git show origin/feature/db-seed-tests-docs:src/main/resources/db/dev/seed_dev_data.sql \
  | docker exec -i skilltrack-db psql -U postgres -d skilltrack_dev -v ON_ERROR_STOP=1
```

This creates `demo@skilltrack.dev` (3 courses, 11 lessons) and `second@skilltrack.dev`.

## Running the tests

The database container must be running.

```bash
./mvnw test
```

The tests run against the local `skilltrack_dev` database (dev profile) so that the team's triggers and
constraints are really exercised. Every test is rolled back: no test data is left behind.

## API

All endpoints work only on the **current user's** data. Another user's course or lesson returns `404`.
Errors are JSON in the standard `ProblemDetail` format; validation errors list each field in `errors`.

### Courses

| Method | Path | Result |
|---|---|---|
| GET | `/api/courses` | My courses, newest first, with progress |
| GET | `/api/courses/{id}` | One of my courses |
| POST | `/api/courses` | Create → `201 Created` + `Location` header |
| PUT | `/api/courses/{id}` | Update |
| DELETE | `/api/courses/{id}` | Delete (its lessons too) → `204 No Content` |

Request body (`title` required; everything else optional):

```json
{ "title": "Spring Boot Fundamentals", "description": "...", "provider": "Udemy",
  "courseUrl": "https://...", "goalId": 1, "status": "ACTIVE",
  "startDate": "2027-01-10", "targetEndDate": "2027-02-10" }
```

- `status`: `ACTIVE`, `PAUSED` or `ARCHIVED`. New courses default to `ACTIVE`; on update, leaving it out keeps the current status.
- `goalId` must be one of the user's own goals (`400` otherwise).
- Progress (`totalLessons`, `completedLessons`, `completionPercent`, `completed`, `studySeconds`) is read from the
  `v_course_progress` view. It is never stored on the course.

### Lessons

| Method | Path | Result |
|---|---|---|
| GET | `/api/courses/{courseId}/lessons` | Lessons in order (`sortOrder` 1, 2, 3 ...) |
| POST | `/api/courses/{courseId}/lessons` | Add at the end → `201 Created` |
| PUT | `/api/courses/{courseId}/lessons/{lessonId}` | Update title, notes, estimated minutes |
| PATCH | `/api/courses/{courseId}/lessons/{lessonId}/completion` | `{ "completed": true }` or `false` |
| PUT | `/api/courses/{courseId}/lessons/order` | `{ "lessonIds": [12, 10, 11] }` – must list every lesson of the course exactly once |
| DELETE | `/api/courses/{courseId}/lessons/{lessonId}` | Delete → `204`; remaining lessons are renumbered without gaps |

`completedAt` and the initial `sortOrder` are filled by database triggers.

### Notifications

| Method | Path | Result |
|---|---|---|
| GET | `/api/notifications` | My notifications whose `notifyAt` has passed, newest first. `?unreadOnly=true` for unread only |
| GET | `/api/notifications/unread-count` | `{ "count": 3 }` |
| PATCH | `/api/notifications/{id}` | `{ "read": true }` or `false` (`readAt` is filled/cleared by a database trigger) |
| PATCH | `/api/notifications/read-all` | Mark all my due notifications read → `204` |
| DELETE | `/api/notifications/{id}` | Delete → `204` |

Users cannot create notifications through the API. Other modules create them in Java with
`NotificationService.createIfAbsent(new NewNotification(...))`. It inserts with
`ON CONFLICT (user_id, dedupe_key) DO NOTHING`, so calling it again with the same `dedupeKey`
for the same user never creates a duplicate (it returns `false`).
Example keys: `GOAL_DEADLINE:<goalId>:<deadline>`, `MILESTONE:COURSE:<courseId>:100`.

### Reminders (automatic)

`ReminderScheduler` runs `ReminderService` **every hour** and creates the notifications listed in the proposal
("reminders for upcoming deadlines, pending goals and planned learning activities, as well as milestone notifications").
It only reads the database; every reminder has a `dedupe_key`, so repeated runs never create duplicates.

| Rule | Source | Type | dedupe_key |
|---|---|---|---|
| Goal/project due within 3 days (today, tomorrow, in N days) | `v_upcoming_deadlines` | `DEADLINE_REMINDER` | `GOAL_DEADLINE:<id>:<deadline>` / `PROJECT_DEADLINE:<id>:<deadline>` |
| Goal past its deadline, not completed | `v_upcoming_deadlines` | `PENDING_GOAL` | `GOAL_OVERDUE:<id>:<deadline>` |
| Project past its deadline, not completed | `v_upcoming_deadlines` | `DEADLINE_REMINDER` | `PROJECT_OVERDUE:<id>:<deadline>` |
| Planned activity (status `PLANNED`) starting within 24 hours | `planned_activities` | `PLANNED_ACTIVITY` | `PLANNED_ACTIVITY:<id>:<start epoch seconds>` |
| Course 100% complete | `v_course_progress` | `MILESTONE` | `MILESTONE:COURSE:<id>:100` |
| Goal completed in the last 7 days | `goals` | `MILESTONE` | `MILESTONE:GOAL:<id>` |
| Learning streak of 3, 7, 14, 30, 60, 100, 200 or 365 days | `get_learning_streak()` | `MILESTONE` | `MILESTONE:STREAK:<days>:<streak start date>` |

Because the deadline (or start time) is part of the key, changing it produces one new reminder for the new date.

Settings (optional): `skilltrack.reminders.enabled` (default `true`; the tests set it to `false`) and
`skilltrack.reminders.cron` (default `0 0 * * * *` = every hour on the hour).
In the `dev` profile, `POST /api/dev/reminders/run` runs the rules immediately and returns how many were created.

### Example

```bash
curl -i http://localhost:8080/api/courses
curl -i -X POST http://localhost:8080/api/courses -H "Content-Type: application/json" \
  -d '{"title":"My course","provider":"YouTube"}'
```

## Login and profiles

| Method | Path | Token? | Result |
|---|---|---|---|
| POST | `/api/auth/register` | no | `{ "fullName", "email", "password", "timezone"? }` → `201`; `409` if the email is taken |
| POST | `/api/auth/login` | no | `{ "email", "password" }` → `accessToken` (valid 1 hour) and the user; `401` if wrong |
| GET | `/api/users/me` | yes | My profile |
| PUT | `/api/users/me` | yes | Update `fullName`, `bio`, `avatarUrl`, `timezone`, `dailyStudyGoalMinutes` |
| PUT | `/api/users/me/password` | yes | `{ "currentPassword", "newPassword" }` → `204` |

Send the token with every other request: `Authorization: Bearer <accessToken>`. Without a valid token the answer is `401`.
To log out, the client deletes its token. Changing the password does not cancel tokens already handed out; they expire within an hour.

**Profiles**

| `SPRING_PROFILES_ACTIVE` | Login | Use it for |
|---|---|---|
| `dev` | none, every request is the demo user | working on a module without logging in |
| `local` | real login | trying the app as real users; uses the database settings from your `application-dev.yml` |
| anything else | real login | set `SKILLTRACK_JWT_SECRET` to a random value of at least 32 characters |

Never use `dev` on a server: it has no login.

## Temporary development code (to remove when authentication is merged)

Login is built by another team member. Until it is merged, two classes in `SkillTrack.dev` are active
**only with the `dev` profile**:

| Class | What it does |
|---|---|
| `DevCurrentUserProvider` | Treats every request as coming from `demo@skilltrack.dev` (configurable with `skilltrack.dev.current-user-email`) |
| `DevSecurityConfig` | Lets `/api/**` requests through Spring Security |
| `DevReminderController` | `POST /api/dev/reminders/run` – runs the reminder rules now (can stay; it is dev-only) |

Course and lesson code depends only on the `SkillTrack.common.CurrentUserProvider` interface.
When authentication is merged, it should provide a real `CurrentUserProvider` (reading the logged-in user
from Spring Security), and the `SkillTrack.dev` package can be deleted. No course or lesson code needs to change.

## Project structure

```
src/main/java/SkillTrack/
├── common/   shared: CurrentUserProvider, exceptions, GlobalExceptionHandler
├── course/   courses and lessons: entities, repositories, DTOs, services, controllers
├── notification/  notification inbox and duplicate-safe creation
└── dev/      TEMPORARY dev-profile-only classes (see above)
```

## Branches

`main` ← `Develop` ← `feature/...` / `chore/...` branches, merged through pull requests into `Develop`.
`application-dev.yml` and passwords are never committed.
