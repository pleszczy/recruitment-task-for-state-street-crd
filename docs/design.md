# Design

A car of a given type is reserved from a date and time for a number of days. The rules live in plain Java objects held
in memory. Micronaut only wires them up and exposes them over REST.

## Packages

| Package                   | Contents                                                                          |
|---------------------------|-----------------------------------------------------------------------------------|
| `domain`                  | `Fleet`, `Car`, `Reservation`, `Period`, `CarType`: the rules                      |
| `domain.exception`        | `CarUnavailableException`, `ReservationNotFoundException`                         |
| `config`                  | `FleetConfiguration`: a `@Factory` that builds the `Fleet` bean at startup          |
| `props`                   | `FleetProperties`: binds `fleet.cars` from `application.yml`                       |
| `infrastructure.rest`     | `ReservationController`, and `ReservationMapper` that turns reservations into DTOs |
| `infrastructure.rest.dto` | Request and response records                                                      |

`config`, `props` and `infrastructure.rest` depend on `domain`, never the other way round. The only Micronaut
annotation in `domain` is `@Introspected` on `Reservation`, which the mapper needs. The others are Lombok (`@Getter`,
`@ToString`, `@RequiredArgsConstructor`, `@Slf4j`), which generates code at compile time and leaves no runtime
dependency, except the SLF4J logger that `@Slf4j` adds to `Fleet`.

## Domain model

![Domain model](diagrams/domain-model.svg)

Source: [`diagrams/domain-model.puml`](diagrams/domain-model.puml)

- **`Fleet`** is the entry point. It holds the cars and an index of every reservation by id. It picks a car for a
  booking, cancels, looks up reservations and counts free cars.
- **`Car`** owns its confirmed bookings and enforces the one rule that matters: it accepts a period only if the period
  overlaps none of them. Its methods are `synchronized`, so the check and the add are a single step.
- **`Reservation`** is a booking of one car for one period. It starts `CONFIRMED`; cancelling sets `CANCELLED` and
  `cancelledAt`. Only `Car` can create or cancel one (package-private), so a reservation can't change state without
  its car knowing.
- **`Period`** is a value object for the half-open interval `[start, end)`. A car returned at 10:00 can go out again at
  10:00.
- **`CarType`** is `SEDAN`, `SUV` or `VAN`. How many cars of each type exist comes from configuration.

**Invariant:** a car never has two confirmed reservations whose periods overlap. `Car.tryBook` is the only place a
reservation is created, and it checks this first.

## Reserving a car

![Reserving a car](diagrams/reserve-sequence.svg)

Source: [`diagrams/reserve-sequence.puml`](diagrams/reserve-sequence.puml)

`Fleet` asks the cars of the requested type, in fleet order, to book the period. The first car that accepts ends the
search. If none accepts, the request fails with `CarUnavailableException`, which the controller answers with 409.

**Concurrency.** Each car is its own lock. When two requests race for the same car, one books it and the other sees the
overlap and moves on to the next car. Requests that end up on different cars don't block each other. The reservation
index is a `ConcurrentHashMap`, and `status` and `cancelledAt` are `volatile`, so reads see a cancellation without
taking the car's lock.

**Virtual threads.** `ReservationController` runs every request on a virtual thread
(`@ExecuteOn(TaskExecutors.VIRTUAL)`), not on Netty's event loop. A booking can wait on a car's lock, and a waiting
virtual thread holds up nothing else, while a waiting event loop thread holds up every connection it serves.

**Why `synchronized`.** It's safe on virtual threads on Java 27. JEP 491 (JDK 24) stopped `synchronized` from pinning a
virtual thread to its carrier thread, which was the main reason to avoid it while virtual threads were new. It's also
the simplest correct option, and the JVM optimizes it well. The `java.util.concurrent` alternatives are older; each
one fits a specific need:

| Option                                | What it gives over `synchronized`                                    | Fit here                                                                                    |
|---------------------------------------|----------------------------------------------------------------------|---------------------------------------------------------------------------------------------|
| `ReentrantLock`                       | Fairness (`new ReentrantLock(true)`), `tryLock` with a timeout, interruptible waits | Would make waiting requests take turns, at some cost in throughput                |
| `ReadWriteLock`                       | Many readers at once, one writer                                     | Lets `isFreeFor` run in parallel, but bookings dominate, so it gains little                 |
| `StampedLock`                         | Optimistic reads with no locking at all                              | Not reentrant: `tryBook` calls `isFreeFor` under the lock, so they'd need restructuring     |
| `AtomicReference` + compare-and-set   | Lock-free: build a new booking list, swap it in, retry on conflict   | Optimistic, like the database option below; cheap because each car has few bookings        |

## Cancelling

`Fleet.cancel` finds the reservation and asks its car to cancel it. The car removes it from its bookings, which frees
the period, and marks it `CANCELLED`. The reservation stays in the fleet's index, so it can still be read. Cancelling
twice changes nothing the second time.

## Database alternative

A shared database would make the service durable and let it run on several instances. The overlap rule would then move
from `Car` into the schema.

![Database schema](diagrams/database-schema.svg)

Source: [`diagrams/database-schema.puml`](diagrams/database-schema.puml)

```sql
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE car (
  id       uuid PRIMARY KEY,
  car_type text NOT NULL CHECK (car_type IN ('SEDAN', 'SUV', 'VAN'))
);

CREATE TABLE reservation (
  id           uuid PRIMARY KEY,
  car_id       uuid NOT NULL REFERENCES car (id),
  start_at     timestamp NOT NULL,
  end_at       timestamp NOT NULL,
  status       text NOT NULL CHECK (status IN ('CONFIRMED', 'CANCELLED')),
  cancelled_at timestamp,
  CHECK (end_at > start_at),
  EXCLUDE USING gist (car_id WITH =, tsrange(start_at, end_at) WITH &&) WHERE (status = 'CONFIRMED')
);
```

The fleet is the rows of `car`, loaded by a migration. `tsrange` is half-open by default, like `Period`. The
constraint needs a GiST index because a B-tree can't check ranges for overlap (`&&`). Core GiST can't check plain
equality on a `uuid`, so `car_id WITH =` also needs the `btree_gist` extension.

Booking picks the first free car of the type in one statement:

```sql
INSERT INTO reservation (id, car_id, start_at, end_at, status)
SELECT gen_random_uuid(), car.id, :start, :end, 'CONFIRMED'
FROM car
WHERE car.car_type = :carType
  AND NOT EXISTS (
    SELECT 1
    FROM reservation
    WHERE reservation.car_id = car.id
      AND reservation.status = 'CONFIRMED'
      AND tsrange(reservation.start_at, reservation.end_at) && tsrange(:start, :end))
LIMIT 1
RETURNING id, car_id;
```

No row returned means no car is free: 409. When two transactions pick the same car, the second insert waits for the
first and then fails with an exclusion violation (SQLSTATE `23P01`). The service retries the statement, which then
picks another car. The query finds a car; the constraint guarantees correctness.

**High concurrency.** The database can use optimistic locking instead of the pessimistic per-car locks of the
in-memory version. `car` gets a `version` column. The service reads a free car with its version, then books it in one
transaction with the insert and:

```sql
UPDATE car SET version = version + 1 WHERE id = :carId AND version = :version;
```

If no row is updated, another booking got to the car first, and the service retries with the next free car. Nothing is
locked while a request is being worked out, and a conflict costs a retry instead of a wait. This pays off when
conflicts are rare, e.g. many cars per type. When every request competes for the last free car, retries pile up. The
exclusion constraint stays as the safety net.

What changes in the code:

- `Car` loses its booking list and its locks and becomes a plain row.
- `Fleet` becomes a service over a repository, e.g. Micronaut Data JDBC, with migrations, e.g. Flyway.
- The overlap rule is written in SQL, in the query and the constraint, instead of in `Car.tryBook`.

|                     | In memory (this solution)        | PostgreSQL                               |
|---------------------|----------------------------------|------------------------------------------|
| Restart or crash    | Every reservation is lost        | Reservations survive                     |
| Instances           | One                              | Many                                     |
| Overlap rule        | `Car.tryBook`                    | Exclusion constraint and booking query   |
| Concurrency control | A JVM lock per car               | The database's constraint and row locks  |
| Infrastructure      | None                             | Database, migrations, connection pool    |

This solution stays in memory because the task asks for an object-oriented design and doesn't expect a
production-ready solution. With the database, the rule would sit in SQL and the domain model would be little more
than data.

## Diagrams

The `.svg` files are rendered from the `.puml` sources with [PlantUML](https://plantuml.com):

```shell
java -jar plantuml.jar -tsvg docs/diagrams/*.puml
```
