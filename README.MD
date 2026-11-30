# EV Charger – backend

## Uruchomienie w Dockerze

1. Plik `.env` w katalogu projektu: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`.
2. `docker compose up --build` → aplikacja na `http://localhost:8080`.

Sekrety nie trafiają do obrazu (`.dockerignore`), tylko do kontenera przez `env_file`.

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
