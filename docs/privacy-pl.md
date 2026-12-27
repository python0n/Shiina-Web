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
| Które konto Discord należy do którego gracza, jeśli je połączysz przyciskiem bota | Komendy bota bez wpisywania nicku i pingi za zabrane #1. `=unlink` u bota to usuwa. |
| Replaye wysłane na stronę albo do bota na Discordzie, żeby powstał z nich film, Twoje ustawienia filmów i dodane skiny | Nagranie filmu. Replay zostaje razem z filmem, żeby dało się go nagrać od nowa, i oba są kasowane po 30 dniach albo gdy usuniesz film. Film jest na [liście na stronie](/videos), chyba że wyłączysz to w ustawieniach filmów, wtedy zobaczą go tylko osoby z linkiem. Skin zostaje, dopóki go nie usuniesz, i każdy może go użyć. |
| Skin i ustawienia gry (przyciemnienie, głośność, kursor i tym podobne), tylko gdy naciśniesz przycisk w ustawieniach TSG Lazer | Żeby Twoje filmy wyglądały jak Twoja gra. Tego skina nie może użyć nikt inny. |
| Komentarze i wiadomości prywatne | Komentarze na stronie, dostarczanie wiadomości, historia rozmów w czacie na stronie |
| Ostatnie wiadomości z kanałów publicznych (7 dni) | Historia kanałów w czacie na stronie |
| Czat meczów multiplayer | Historia meczu, widoczna tylko dla obsługi |
| Notatki tsgsamy: pojedyncze zdania z otwartych kanałów i z wiadomości do niej | Żeby pamiętała, o czym rozmawialiście. Szczegóły niżej. |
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

## Co pamięta tsgsama

tsgsama to bot. Żeby dało się z nią normalnie rozmawiać, zapamiętuje pojedyncze zdania o planach i zainteresowaniach, na przykład "jutro mam turniej".

- Bierze je z kanałów otwartych dla wszystkich (w grze i na naszym Discordzie) oraz z wiadomości, które sam jej wyślesz. Nie widzi Twoich rozmów z innymi ani czatu w pokojach multi.
- Wraca do nich tylko w wiadomościach prywatnych. To, co było na otwartym kanale, może tam powtórzyć innym. To, co napisałeś jej prywatnie, przypomni tylko Tobie.
- Filtr odrzuca zdania o zdrowiu, związkach, pieniądzach, wierze, polityce, hasła, adresy i numery. Filtr może czegoś nie wyłapać, więc nie pisz jej takich rzeczy.
- Zdania z kanałów znikają po 30 dniach, z prywatnych wiadomości po 90. O jednej osobie pamięta najwyżej 15. Skasowanie wiadomości na Discordzie kasuje też notatkę.
- Wszystko zostaje na naszym serwerze i nie trafia do żadnej zewnętrznej usługi AI.

Napisz do niej "co o mnie pamiętasz?", żeby to zobaczyć, "zapomnij o mnie", żeby skasować, albo "nie zapamiętuj mnie", żeby nic więcej o Tobie nie zapisywała. Jeśli konta w grze i na Discordzie masz niepołączone, napisz to w obu miejscach.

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
