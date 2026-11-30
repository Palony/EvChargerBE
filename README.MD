# EV Charger – backend

## Technologie

- **Java 21**, **Spring Boot 4.2**, Maven
- **Spring Web MVC** – REST API, **RestClient** – Carbon Intensity API
- **Spring Data JPA** (Hibernate), **PostgreSQL** (Supabase)
- **Flyway** – migracje schematu i dane startowe ładowarek
- **Bean Validation** – walidacja parametrów
- **Lombok**
- **Spring Boot Actuator** – health check
- **JUnit 5**, **Mockito**, **Testcontainers** (PostgreSQL) – testy
- **Docker** + Docker Compose – konteneryzacja, wdrożenie na Render

## Decyzje projektowe

### Dlaczego te technologie

- **Spring Boot** – gotowe REST, JPA, walidacja, obsługa błędów i klient HTTP w jednym
  ekosystemie; mniej własnej infrastruktury, więcej czasu na logikę.
- **PostgreSQL** – ma ograniczenie `EXCLUDE` na zakresach czasu, więc to baza gwarantuje brak
  nakładających się rezerwacji, nawet przy równoległych żądaniach. W MySQL czy H2 trzeba by
  to robić blokadami w aplikacji.
- **Supabase** – darmowy, zarządzany Postgres, bez stawiania własnego serwera.
- **Flyway** – schemat w wersjonowanych plikach SQL zamiast `ddl-auto=update`; Hibernate tylko
  sprawdza zgodność (`validate`). Ograniczeń `EXCLUDE`/`CHECK` Hibernate i tak by nie wygenerował.
- **Testcontainers** – testy z prawdziwym Postgresem; H2 nie obsługuje `EXCLUDE`, więc mocki
  i baza w pamięci nie sprawdziłyby najważniejszej reguły.
- **Docker** – ten sam obraz lokalnie i na Renderze; Render nie ma natywnego środowiska Java.

### Kluczowe decyzje w kodzie

- **Kolizje rezerwacji pilnuje baza** – serwis sprawdza kolizję, żeby dać czytelny błąd, ale
  ostatecznie decyduje `EXCLUDE` (błąd `23P01` → `409`). Dwa równoczesne żądania nie przejdą.
- **Przedziały `[start, end)`** – rezerwacje „styk w styk” (10–12 i 12–14) są dozwolone.
- **Czas w UTC, doby w `Europe/London`** – baza trzyma `timestamptz`, a dni i limit „+1 miesiąc”
  liczone są w czasie brytyjskim, bo dane dotyczą sieci UK (zmiana czasu latem/zimą).
- **Anulowanie bez usuwania** – status `CANCELLED`; zostaje historia, a `EXCLUDE` obejmuje tylko
  `ACTIVE`, więc anulowanie od razu zwalnia termin.
- **`Clock` wstrzykiwany do serwisów** – testy ustawiają dowolny „teraz” (np. dzień zmiany czasu).
- **Interfejs `EnergyMixClient`** – serwisy nie zależą od HTTP; w testach podmieniany mockiem.
- **Timeouty klienta HTTP** – zawieszone Carbon Intensity API daje `503`, a nie wiszące żądanie.
- **Jednolite błędy** – `ProblemDetail` (RFC 9457) z jednego `GlobalExceptionHandler`.
- **DTO zamiast encji** – odpowiedzi nigdy nie zawierają `clientId` ani cudzych id rezerwacji.

### Dlaczego nie ma autoryzacji
- Brak czasu na zrobienie dopracozywanej autoryzacji, dlatego zdecydowałem się na prostsze rozwiązanie
- Zamiast tego frontend wysyła w nagłówku `X-Client-Id` losowy identyfikator (np. UUID).
  To **identyfikacja, a nie uwierzytelnienie** – kto zna cudzy identyfikator, może działać w jego imieniu.
- Ryzyko jest ograniczone:
  - serwer sprawdza format identyfikatora,
  - cudza rezerwacja zwraca `404` (nie zdradza, że istnieje),
  - API nigdy nie zwraca cudzych identyfikatorów, więc nie da się ich podejrzeć,
  - `occupied` pokazuje tylko zajęte terminy, bez danych właściciela.
- Identyfikator odczytuje tylko `CurrentUserProvider`. Prawdziwe logowanie (Spring Security
  + JWT/OAuth2) wymaga zmiany tylko w tej klasie – serwisy już dostają `clientId` jako parametr.

## Uruchomienie w Dockerze

1. Plik `.env` w katalogu projektu: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`.
2. `docker compose up --build` → aplikacja na `http://localhost:8080`.

## API

Bazowa ścieżka: `/api`. Czasy w ISO 8601, zwracane w UTC (`...Z`).

| Metoda | Ścieżka | Opis | `X-Client-Id` |
|---|---|---|---|
| GET | `/api/generation` | Miks energetyczny na dziś, jutro i pojutrze | – |
| GET | `/api/optimal-Window?hours=N` | Najczystsze okno ładowania w ciągu 48 h | – |
| GET | `/api/chargers` | Lista ładowarek | – |
| GET | `/api/reservations` | Moje rezerwacje | wymagany |
| GET | `/api/reservations/occupied?chargerId=` | Zajęte terminy | – |
| POST | `/api/reservations` | Nowa rezerwacja | wymagany |
| PATCH | `/api/reservations/{id}/cancel` | Anulowanie rezerwacji | wymagany |

### Użytkownik – nagłówek `X-Client-Id`

- Identyfikator klienta (np. UUID generowany przez frontend): 1–64 znaki `A-Z a-z 0-9 - _`.
- Brak lub zły format → `400`.

### `GET /api/generation`

- Średni udział paliw (%) dla 3 dób liczonych w czasie Londynu, posortowane po dacie.
- `cleanEnergy` – % czystej energii (biomass, nuclear, hydro, wind, solar).

```json
[
  {
    "date": "2026-11-30",
    "averageGeneration": { "wind": 41.5, "gas": 22.1, "nuclear": 15.3, "...": 0.0 },
    "cleanEnergy": 68.42
  }
]
```

### `GET /api/optimal-Window?hours=N`

- `hours` – długość ładowania, 1–6 (inaczej `400`).
- Szuka ciągłego okna o najwyższym średnim % czystej energii w najbliższych 48 h (od najbliższego pełnego półgodzinnego interwału).

```json
{ "from": "2026-12-01T02:00:00Z", "to": "2026-12-01T05:00:00Z", "cleanEnergy": 74.1 }
```

### `GET /api/chargers`

```json
[ { "id": 1, "code": "CH-01", "name": "Ładowarka 1", "location": "Parking A", "powerKw": 22 } ]
```

### `GET /api/reservations`

- Wszystkie rezerwacje użytkownika (także `CANCELLED`), od najwcześniejszej.

```json
[
  {
    "id": 10, "chargerId": 1, "chargerCode": "CH-01",
    "startTime": "2026-12-01T10:00:00Z", "endTime": "2026-12-01T12:00:00Z",
    "status": "ACTIVE"
  }
]
```

### `GET /api/reservations/occupied?chargerId=1`

- Aktywne rezerwacje, które jeszcze się nie skończyły; `chargerId` opcjonalny (bez niego – wszystkie ładowarki).
- Bez id rezerwacji i danych użytkownika – tylko do zaznaczenia zajętych terminów.

```json
[ { "chargerId": 1, "startTime": "2026-12-01T10:00:00Z", "endTime": "2026-12-01T12:00:00Z" } ]
```

### `POST /api/reservations`

```json
{ "chargerId": 1, "startTime": "2026-12-01T10:00:00Z", "hours": 2 }
```

- `201` + rezerwacja (format jak w `GET /api/reservations`).
- `400` – brak pola, `hours` spoza 1–6, start w przeszłości lub później niż „dziś + 1 miesiąc” (data w Londynie).
- `404` – ładowarka nie istnieje.
- `409` – termin nakłada się na inną aktywną rezerwację tej ładowarki (styk, np. 10–12 i 12–14, jest dozwolony).

### `PATCH /api/reservations/{id}/cancel`

- Zmienia status na `CANCELLED` (rekord zostaje), zwraca `200` + rezerwację.
- `404` – rezerwacja nie istnieje lub należy do kogoś innego.
- `409` – już anulowana.

### Błędy

Format [Problem Details](https://www.rfc-editor.org/rfc/rfc9457) (`application/problem+json`):

```json
{ "type": "about:blank", "title": "Conflict", "status": 409, "detail": "Charger is already reserved in this time slot", "instance": "/api/reservations" }
```

| Kod | Kiedy |
|---|---|
| 400 | Błędne dane / nagłówek |
| 404 | Brak zasobu |
| 409 | Kolizja terminów, ponowne anulowanie |
| 503 | Carbon Intensity API niedostępne lub zwróciło za mało danych |

## Testy

Uruchomienie: `.\mvnw.cmd test`

Testuję miejsca, gdzie błąd nie wywala aplikacji, tylko po cichu daje zły wynik.

- **Strefy czasowe i zmiana czasu** – API działa w UTC, a doba w Londynie. Pomyłka
  przesuwa dane o godzinę i nikt tego nie zauważy (testy wyłapały taki błąd).
- **Procent czystej energii** – to główna liczba, na podstawie której użytkownik
  decyduje, kiedy ładować.
- **Grupowanie po dobach** – interwał przypisany do złego dnia psuje średnie dwóch dób naraz.
- **Niepełne dane z API** – nie mamy wpływu na zewnętrzne API, a aplikacja nie może
  przez nie paść.
- **Klient HTTP** – zły format daty w URL-u oznacza dane z innego okresu, a awaria
  API powinna dać czytelny błąd, a nie stack trace.
- **Rezerwacje – reguły biznesowe** (`ReservationServiceTest`, mocki) – długość 1–6 h,
  brak startu w przeszłości, 404 dla nieistniejącej ładowarki, 409 przy kolizji.
  Odpowiedź nie zawiera `clientId`.
- **Rezerwacje – limit miesiąca** (`ReservationServiceTest`) – start najpóźniej w dniu
  „dziś + 1 miesiąc”. Testy sprawdzają granicę z obu stron (ostatni dzień przechodzi, następny
  dostaje 400) i to, że liczy się data w Londynie, a nie w UTC: latem 23:30 UTC to już
  następny dzień w Londynie. Pomyłka o jeden dzień na granicy to najczęstszy błąd w takich regułach.
- **Rezerwacje – baza danych** (`ReservationServiceIntegrationTest`, Testcontainers) –
  mocki nie sprawdzą ograniczeń z migracji, więc testy idą na prawdziwym Postgresie:
  - nakładające się rezerwacje → 409, „styk w styk” (np. 10–12 i 12–14) dozwolone,
  - anulowana rezerwacja zwalnia termin,
  - `EXCLUDE` blokuje kolizję nawet z pominięciem serwisu, `CHECK` odrzuca 7 h,
  - 8 równoległych żądań na ten sam termin → dokładnie 1 sukces, 7 × 409.
    To jedyny test wyścigu: dwa żądania mogą jednocześnie przejść sprawdzenie
    w serwisie i wtedy rozstrzyga baza.

Testy z bazą wymagają uruchomionego Dockera (kontener `postgres:17-alpine`);
żaden test nie łączy się z Supabase.
