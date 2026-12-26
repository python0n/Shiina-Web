placeholder
icon:fa-solid fa-user-shield
route:privacy-pl
krz  :Prywatność
title:Prywatność
navbar:false
footer:true
behindLogin:false

Co taksiegra o tobie zapisuje, po co, kto to widzi i jak to usunąć.

> [!NOTE]
> Ten dokument obowiązuje od 23.12.2026. Wcześniej był częścią [regulaminu](/docs/rules).

## Co serwer przechowuje

Serwer zbiera tylko to, czego potrzebuje do działania i pilnowania [regulaminu](/docs/rules). Danych nie sprzedajemy i nie przekazujemy nikomu dalej.

| Co | Po co |
|---|---|
| Nick, e-mail, kraj, data rejestracji | Konto. E-mail nie jest pokazywany publicznie. |
| Hasło | Logowanie. Zapisane wyłącznie w postaci zaszyfrowanej, admin go nie widzi. |
| Wyniki, powtórki, statystyki, ulubione mapy, oceny map | Rankingi i profil |
| Liczby policzone z Twoich powtórek: jak trafiasz skoki i streamy (widzisz je tylko Ty). Z powtórek na Twoim komputerze liczy je TSG Lazer, gdy sam to włączysz, i wysyła same liczby, bez powtórek. Do tego playcount z bancho, jeśli go wpiszesz | Training center |
| Pojedynki TSG!tilt: z kim grałeś, na jakich mapach i z jakim wynikiem | Historia pojedynków i postęp z tsgsamą |
| Avatar, baner, opis profilu, nick Discorda (jeśli go podasz) | Profil |
| Komentarze i wiadomości prywatne | Komentarze na stronie, dostarczanie wiadomości, historia rozmów w czacie na stronie |
| Ostatnie wiadomości z kanałów publicznych (7 dni) | Historia kanałów w czacie na stronie |
| Czat meczów multiplayer | Historia meczu, widoczna tylko dla obsługi |
| Tagi, które dajesz mapom w TSG Lazer | Opisy map w grze. Inni widzą liczbę głosów, nie nicki. |
| Zrzuty ekranu wysłane z gry | Link do pokazania innym. Zobaczy go każdy, kto zna adres. |
| Suma kontrolna gry i tempo gry zmierzone na serwerze przy wynikach z TSG Lazer | Bezpieczeństwo i wykrywanie nadużyć |
| Zgłoszenia graczy i komentarzy z TSG Lazer | Rozpatruje je obsługa |
| Błędy TSG Lazer: opis błędu, wersja gry, system, mapa, mody i ostatnie linie logu gry | Naprawianie gry. Gra wysyła je sama, gdy coś się zepsuje. Nazwa twojego folderu użytkownika jest usuwana, zanim raport opuści komputer. |
| Powiadomienia (np. o zaakceptowanym replayu albo zabranym #1) | Dzwonek na stronie |
| Identyfikator telefonu nadany przez Google, jeśli zalogujesz się w aplikacji TSG na Androida | Powiadomienia na telefon. Znika, gdy się w niej wylogujesz, usuniesz konto albo telefon przestanie je odbierać. |
| Adres IP i wersja klienta przy logowaniu z gry (z ostatnich 90 dni) | Bezpieczeństwo i wykrywanie nadużyć |
| Skróty identyfikatorów sprzętu wysyłane przez klienta osu! (karty sieciowej, dysku, instalacji) | Wykrywanie niezgłoszonych drugich kont. Serwer dostaje tylko skróty (hashe), nie same numery. |
| Adres IP, przeglądarka i przybliżony kraj przy logowaniu na stronę | Lista aktywnych sesji w ustawieniach konta |

Logi serwera i strony, w których jest adres IP, są usuwane najpóźniej po 30 dniach.

## Czat i wiadomości

- Wiadomości prywatne są zapisywane na serwerze bez limitu czasu: dzięki temu docierają do osób offline, a w czacie na stronie widzisz historię swoich rozmów. Historię rozmowy widzą tylko jej uczestnicy.
- Ostatnie wiadomości z kanałów publicznych (np. #osu) są widoczne w czacie na stronie przez 7 dni.
- Czat meczów multiplayer (z gry, z TSG Lazer, ze strony i z IRC, także w pokojach z hasłem) jest zapisywany przy historii meczu. Widzi go tylko obsługa serwera, na przykład przy sprawdzaniu zgłoszeń.

## Ciasteczka

Strona używa tylko trzech ciasteczek, wszystkie są niezbędne do działania:

- `shiina` - utrzymuje zalogowanie. Wygasa po 1 dniu bez wizyty na stronie, a z opcją „Zapamiętaj mnie” po 30 dniach bez wizyty.
- `lang` - zapamiętuje wybrany język strony. Wygasa po roku.
- `tsg_known` - zapamiętuje, jakie konto było ostatnio używane w tej przeglądarce (także po wylogowaniu), żeby przed ponowną rejestracją przypomnieć o zasadzie jednego konta. Wygasa po 2 latach.

Nie ma ciasteczek reklamowych ani śledzących, dlatego strona nie pokazuje banera o ciasteczkach.

## Usługi zewnętrzne

- **Cloudflare** - część ruchu do strony przechodzi przez ich serwery, a ich weryfikacja Turnstile chroni formularze przed botami.
- **catboy.best i osu.direct** - źródła map pobieranych w grze i na stronie. Pobieranie idzie przez serwer taksiegra, więc widzą adres serwera, nie twój.
- **DB-IP** - kraj na podstawie adresu IP serwer sprawdza w ich bazie, która leży na serwerze taksiegra, więc twój adres nie jest nigdzie wysyłany. Baza: [IP Geolocation by DB-IP](https://db-ip.com), licencja CC BY 4.0.
- **Brevo** - wysyła maile z resetem hasła i potwierdzeniem zmiany hasła. Dostaje twój adres e-mail, nick i treść maila.
- **osu! (ppy.sh)** - okładki i podglądy muzyki map na stronie i w TSG Lazer ładują się prosto z serwerów osu!, więc widzą one twój adres IP.
- **Google (Firebase)** - tylko w aplikacji TSG na Androida. Przez ich serwery telefon dostaje sygnał, że jest coś nowego. W sygnale jest sam rodzaj powiadomienia, a treść aplikacja pobiera prosto z taksiegra.
- **YouTube** - filmy, które gracze wstawiają na swoje strony profilu, ładują się z serwerów YouTube (youtube-nocookie.com). Gdy oglądasz taki profil, YouTube widzi twój adres IP.

## Twoje dane

- Kopię swoich danych pobierzesz w ustawieniach konta, w sekcji danych.
- O usunięcie konta poprosisz w ustawieniach albo pisząc do admina. Admin sprawdza prośbę i usuwa konto razem z wynikami, statystykami i wiadomościami. Potem nie da się tego cofnąć, ale do czasu rozpatrzenia możesz anulować prośbę.
- Wpisy o działaniach obsługi (restrykcje, zmiany uprawnień, czyszczenie wyników, akcje w panelu) zostają po usunięciu konta, przypisane do numeru konta. Są potrzebne, żeby dało się sprawdzić, kto i dlaczego coś zrobił.
- Jeśli usuwane konto ma restrykcję, przez rok zostają jego nick i skróty identyfikatorów sprzętu, żeby nie dało się obejść restrykcji nowym kontem. Po roku znikają same. Przy kontach bez restrykcji nic nie zostaje.
- Serwer codziennie robi kopię zapasową i trzyma 7 ostatnich. Usunięte dane znikają z kopii zapasowych najpóźniej po 7 dniach.

## Kontakt

W sprawach swoich danych napisz do admina (Python-) w grze albo na adres **python@taksiegra.ovh**. Pod tym adresem może napisać też ktoś bez konta, np. rodzic albo opiekun gracza.
