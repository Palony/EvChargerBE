# EV Charger – backend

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
