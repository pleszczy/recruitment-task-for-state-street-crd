# Car rental

A simulated car rental system. A customer reserves a car of a given type from a date and time for a number of days. The system books a car of that type that is
free for the whole period, or refuses when none is. Reservations can also be listed, looked up, canceled and availability checked through a REST API.

## Functional requirements

- Reserve a car of a given type at a desired date and time for a given number of days.
- There are 3 types of cars: Sedan, SUV and Van.
- The number of cars of each type is limited: 5 sedans, 3 SUVs and 2 vans, set in
  `src/main/resources/application.yml`.

## Non-functional requirements

- **Object-oriented design.** It's a recruitment task meant to test the good old object-oriented principles. A database with transactions and
  constraints would make it simpler, but it would hide the domain design and basic concurrency issues e.g. overbooking.
- **Unit tests** prove the system meets the functional requirements.
- **Not production-ready, no infrastructure.** The task doesn't expect a production-ready solution and  asks to avoid purely infrastructural elements, so everything is held in memory and no database is used.

## Architecture

A Micronaut service with the rules in plain Java objects. Micronaut only wires them up and exposes them over REST.

- **`infrastructure.rest`:** `ReservationController` turns HTTP requests into calls on the domain and its exceptions
  into 409 or 404. `ReservationMapper` turns reservations into response DTOs.
- **`config`, `props`:** `FleetConfiguration` builds the `Fleet` at startup from `fleet.cars` in `application.yml`.
- **`domain`:** `Fleet` picks a car for a booking. Each `Car` accepts a period only if it overlaps none of its
  bookings. `Reservation` is a booking of one car, and `Period` its half-open interval `[start, end)`.

Dependencies point into `domain`, never out of it.

![Architecture](docs/diagrams/architecture.svg)

A reservation asks the cars of the requested type, in fleet order, until one accepts. Each car is its own lock, so
checking for an overlap and adding the booking happen as one step, and two requests can't book the same car for
overlapping periods.

![Reserving a car](docs/diagrams/reserve-flow.svg)

More detail is in [`docs/design.md`](docs/design.md).

## Prerequisites

- JDK 27

## Run

```shell
./gradlew test   # run the tests
./gradlew run    # start the API on http://localhost:8080
```

## The API

| Method and path | What it does | Success | Errors |
|---|---|---|---|
| `POST /reservations` | Book the first free car of the type | **201** + `Location: /reservations/{id}` | 400 invalid body, **409** no car free |
| `GET /reservations?carType=VAN` | List reservations, optionally of one type | 200 | 400 unknown type |
| `GET /reservations/{id}` | One reservation (also cancelled ones) | 200 | 400 malformed UUID, **404** unknown id |
| `DELETE /reservations/{id}` | Cancel; frees the car for that period | 200 + the cancelled reservation | 400, 404 |
| `GET /availability?carType=&start=&days=` | How many cars of the type are free for the whole period | 200 | 400 |

`carType` is `SEDAN`, `SUV` or `VAN`. `start` is a local date-time, e.g. `2027-06-01T10:00`. `days` is 1 to 365.

```shell
curl -i -X POST localhost:8080/reservations -H 'Content-Type: application/json' \
     -d '{"carType":"VAN","start":"2027-06-01T10:00","days":3}'
# 201 {"id":"…","carId":"…","carType":"VAN","startAt":"2027-06-01T10:00:00","endAt":"2027-06-04T10:00:00","status":"CONFIRMED"}

curl localhost:8080/reservations

curl 'localhost:8080/reservations?carType=VAN'

curl localhost:8080/reservations/{id}

curl -X DELETE localhost:8080/reservations/{id}
# 200 {"id":"…","carId":"…","carType":"VAN","startAt":"2027-06-01T10:00:00","endAt":"2027-06-04T10:00:00","status":"CANCELLED","cancelledAt":"2026-12-21T17:10:48.913"}

curl 'localhost:8080/availability?carType=VAN&start=2027-06-01T10:00&days=3'
# {"carType":"VAN","start":"2027-06-01T10:00:00","days":3,"availableCars":2}
```

The same requests for IntelliJ's HTTP client are in [`src/main/resources/reservations.http`](src/main/resources/reservations.http).

## A booking, in plain words

1. The client sends `{"carType":"SUV","start":"2027-01-10T10:00","days":3}`.
2. Netty reads the bytes. Micronaut finds the route `POST /reservations` and turns the JSON into a `CreateReservationRequest` record, using a deserializer generated at compile time.
3. The request moves to a **virtual thread** (because of `@ExecuteOn(TaskExecutors.VIRTUAL)`).
4. A generated **validation proxy** checks `@NotNull`, `@FutureOrPresent`, `@Min(1)`, `@Max(365)`. If any fail, the response is 400 and your method never runs.
5. `ReservationController.reserve` calls `fleet.reserve(SUV, start, 3)`.
6. The `Fleet` builds `Period[start, start+3d)` and asks each SUV in turn: "`tryBook(period)`?"
7. Each `Car.tryBook` is `synchronized`: under the car's own lock it checks for overlaps and, if free, adds the reservation. The first car that says yes ends the search.
8. No car said yes → `CarUnavailableException` → the controller's `@Error` handler → **409**.
9. A car said yes → the reservation goes into the `Fleet`'s `ConcurrentHashMap` index (by id) → the mapper turns it into a `ReservationResponse` → **201** with a `Location` header.

## Limitations

- **In memory, one instance only, on purpose.** A crash or restart loses every reservation. The service can't be scaled out.
  An easy fix is a shared database e.g. PostgreSQL with an exclusion constraint that makes overbooking impossible:
  `EXCLUDE USING gist (car_id WITH =, tsrange(start_at, end_at) WITH &&) WHERE (status = 'CONFIRMED')`.
  It was left out because the task asks for an object-oriented design and doesn't expect a production-ready solution.
  The constraint would do the overbooking check in SQL and hide the domain model that does it now.
- **Not designed for high concurrency.** Booking uses pessimistic locking: each car is locked (`synchronized`) while
  it's checked and booked and every request for a type tries the cars in the same order, so concurrent requests for
  one type wait on each other. The locks aren't fair either, so a waiting request can be overtaken by later ones. The
  results stay correct, but throughput drops as more clients book the same type at once.
- **Availability** A car reported free can be booked by someone else before the client books it.
  The booking itself is still safe.
- **No idempotency.** A client that retries a `POST` after a timeout can book twice. The fix is an
  `Idempotency-Key` header, with a retry returning the original reservation.
- **Local wall-clock time.** Times have no time zone. `start` is checked against the server's clock in the server's
  time zone, and `cancelledAt` is the server's local time, so a client in another time zone can be off by hours.
- **A booking can't start "now".** A start in the past is rejected, and that's checked to the millisecond. So a
  start of 14:02 sent at 14:02:30 is already 30 seconds in the past and answers 400.
- **Reservations are kept forever,** possible memory leak
- **An interview proof of concept, far from production-ready.** It's missing:
  - **Security:** no authentication or authorization, so anyone can read or cancel any reservation. No TLS (Transport Layer Security).
  - **SLAs and SLOs:** no SLA committed to customers and no SLOs behind it e.g. 99.9% of bookings succeed within
    300 ms
  - **Observability:** only log lines. No metrics for e.g. latency, traffic, errors, saturation.
    No tracing, health checks or dashboards.
  - **Alerting and on-call**
  - **Durability:** no persistence or backups
  - **Availability and scalability:** a single instance, so a crash is an outage. No redundancy, no
    horizontal scaling, no load testing or capacity planning.
  - **Resiliency:**
    - No rate limiting, backpressure or load shedding, so a burst of requests can overload the single instance.
    - No request timeouts.
    - No retries with backoff, so a transient failure fails the request.
    - No circuit breakers on the REST API, so a flood of requests can take the service down.
    - No bulkheads, e.g. a bounded connection pool for the database, so one slow dependency can tie up every thread.
  - **Delivery:** no CI/CD pipeline, container image or infrastructure/helm code etc.
  - **API:** no versioning, and `GET /reservations` returns everything, with no pagination.
- **The 365-day limit is an assumption.** The task sets no maximum rental length.

---

## Micronaut 5.2.10 Documentation

- [User Guide](https://docs.micronaut.io/5.2.x/core/)
- [API Reference](https://micronaut-projects.github.io/micronaut-docs/5.2.x/api/)
- [Configuration Reference](https://docs.micronaut.io/5.2.x/configuration-reference/)
- [Micronaut Guides](https://guides.micronaut.io/index.html)

---

- [Shadow Gradle Plugin](https://gradleup.com/shadow/)
- [Micronaut Gradle Plugin documentation](https://micronaut-projects.github.io/micronaut-gradle-plugin/latest/)
- [GraalVM Gradle Plugin documentation](https://graalvm.github.io/native-build-tools/latest/gradle-plugin.html)

## Feature micronaut-aot documentation

- [Micronaut AOT documentation](https://micronaut-projects.github.io/micronaut-aot/latest/guide/)

## Feature serialization-jackson documentation

- [Micronaut Serialization Jackson Core documentation](https://micronaut-projects.github.io/micronaut-serialization/latest/guide/)

## How the project was setup

### Installed Micronaut CLI

```shell
choco install micronaut
```

### Created the app

```mn create-app com.statestreet.recruitment-task```
