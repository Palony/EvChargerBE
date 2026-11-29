# EV Charger – backend

Spring Boot 4.2, Java 21, Maven, PostgreSQL (Supabase)
Aplikację webowa dla użytkownika samochodu elektrycznego, która pozwala:
1. sprawdzić, jak "zielony" jest miks energetyczny Wielkiej Brytanii w najbliższych
   dniach,
2. znaleźć najlepszy moment na ładowanie auta,
3. zarezerwować wybraną ładowarkę na wybrany termin i zarządzać rezerwacjami.

## Komendy
- Build: `.\mvnw.cmd clean compile`
- Testy: `.\mvnw.cmd test`

## Struktura
- `client/` – komunikacja z Carbon Intensity API (+ `client/dto` – kształt zewnętrznego API)
- `service/` – logika biznesowa
- `controller/` – REST API, `dto/` – DTO zwracane frontendowi
- `exception/` – wyjątki + globalny handler

## Czas i dane energetyczne
- Czas przechowuj w UTC (`timestamptz`), granice dób licz w `Europe/London`.
- Czysta energia: biomass, nuclear, hydro, wind, solar.
- Każda nowa logika w `service/` musi mieć testy jednostkowe.
- Tłumacz, co zmieniasz i dlaczego 


## Rezerwacje
- Trwają od 1 do 6 pełnych godzin, nie mogą zaczynać się w przeszłości.
- Rezerwacje tej samej ładowarki nie mogą się nakładać (ograniczenie `EXCLUDE` w bazie); różne ładowarki mogą być zajęte jednocześnie.
- Anulowanie = zmiana statusu na `CANCELLED`, bez usuwania rekordu.
- Użytkownik identyfikowany przez nagłówek `X-Client-Id` (przez `CurrentUserProvider`); nigdy nie zwracaj cudzych identyfikatorów.
- Kody błędów: 400 walidacja, 404 brak zasobu, 409 kolizja, 503 niedostępne zewnętrzne API.


## Zasady pracy
- Każda nowa logika w `service/` musi mieć testy jednostkowe.
- Nie commituj niczego bez mojej zgody.
- Tłumacz, co zmieniasz i dlaczego