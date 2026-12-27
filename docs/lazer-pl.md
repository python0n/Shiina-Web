placeholder
icon:fa-solid fa-gamepad
route:lazer-pl
krz  :TSG Lazer
title:TSG Lazer
navbar:false
footer:true
behindLogin:false

TSG Lazer to własny klient taksiegra, zrobiony na bazie osu!lazer. Grasz na nim tym samym kontem co w stable, a wyniki trafiają do tych samych rankingów. Do tego ma tryb [TSG!cheat](/leaderboard?mode=12).

## Pobieranie

| System | Plik |
|---|---|
| Windows 10 i 11 (64-bit) | [TsgLazer-win-Setup.exe](https://taksiegra.ovh/downloads/lazer/TsgLazer-win-Setup.exe) |
| Linux (64-bit) | [TsgLazer.AppImage](https://taksiegra.ovh/downloads/lazer/TsgLazer.AppImage) |

Każdy plik ma około 190 MB. Na macOS i telefony na razie nie ma wersji.

**Windows:** uruchom plik. Gra zainstaluje się sama, bez uprawnień administratora, i doda skrót **TSG Lazer** na pulpicie i w menu Start. Windows może pokazać ostrzeżenie „System Windows ochronił ten komputer”, bo instalator nie ma płatnego podpisu. Kliknij „Więcej informacji”, a potem „Uruchom mimo to”.

**Linux:** nadaj plikowi prawo do uruchamiania i go włącz:

```bash
chmod +x TsgLazer.AppImage
./TsgLazer.AppImage
```

Jeśli pojawi się błąd o FUSE, uruchom go tak: `APPIMAGE_EXTRACT_AND_RUN=1 ./TsgLazer.AppImage`.

### Aktualizacje

Gra sama sprawdza, czy jest nowa wersja, i pobiera ją w tle. Po pobraniu kliknij powiadomienie albo po prostu uruchom grę ponownie. Zwykle pobiera się tylko to, co się zmieniło.

### Oddzielnie od innych osu!

TSG Lazer ma własny folder na mapy, skiny i ustawienia. Nie rusza zwykłego osu! ani oficjalnego osu!lazer i możesz mieć wszystkie naraz. Przy pierwszym uruchomieniu kreator proponuje import map i skinów z osu! (stable).

### Tablet

Jeśli używasz własnego OpenTabletDrivera, wyłącz tablet w ustawieniach gry (Ustawienia, Sterowanie, Tablet). Inaczej działają dwa sterowniki naraz i kursor może się spóźniać albo skakać. Na Linuksie włącz też w ustawieniach myszy opcję „High precision mouse”.

## Co jest wspólne ze stable

- **Konto i hasło** - te same co na stronie i w stable. Nowe konto zakładasz [na stronie](/register).
- **Wyniki, pp i rankingi** - punkty są liczone wzorem ze stable, więc wyniki z obu klientów leżą na jednej liście. Relax i Autopilot przełączają rankingi i profil tak jak w stable.
- **Powtórki** - wyniki z lazera obejrzysz na stronie, a wyniki ze stable w lazerze.
- **Znajomi, blokady, ulubione, komentarze i klany.**
- **Lista osób online** - gracze obu klientów widzą się nawzajem.
- **Mapy z serwera** - także te wysłane przez graczy (BSS). Swoją mapę wyślesz prosto z edytora gry, tak jak w stable.
- **Czat** - te same kanały i prywatne wiadomości co w stable i na stronie.
- **Oglądanie na żywo** - w obie strony. Ze stable nie obejrzysz tylko gry na modach, których stable nie zna, np. na własnym tempie.
- **Punkty, celność, ocena i pp w trakcie gry** - liczone tak samo jak w rankingach. Wyjątek to ranking lokalny, w nim punkty, celność i ocena są z lazera.
- **Status na Discordzie** - pokazuje, w co grasz. Wyłączysz go w ustawieniach gry, w sekcji Online.

## Mody

Zapisuje się wynik z każdym modem lazera. Rankingowe są mody ze stable, Classic oraz te, które liczy oficjalny serwer, do tego **Daycore** i **dowolne tempo** w DT, NC, HT i DC: NC na 1.25x daje pp policzone dla 1.25x. Pozostałe mody (np. zmieniona trudność albo Magnetised) zapisują się na profilu bez pp i bez miejsca w rankingu.

## Multiplayer

W menu wybierz Multi. Przy zakładaniu pokoju **Who can join** mówi, czy jest dla stable i lazera (**Stable and lazer**), czy tylko dla TSG Lazer (**Only TSG Lazer**). Na początku jest dla obu: gracze obu gier go widzą, grają w nim razem i mają jeden czat, działają też komendy `!mp`. Taki pokój ma do 16 miejsc, jedną mapę naraz i mody ze stable, a gra się na punkty (Head To Head albo Team VS). Gdy przy tworzeniu wybierzesz coś, co ma tylko lazer, np. własne tempo, inny mod, freestyle albo wspólną playlistę, pokój jest tylko dla TSG Lazer, a gra pisze dlaczego. Taki pokój jest oznaczony na liście, stable go nie widzi, a gdy zaprosisz kogoś, kto gra na stable, BanchoBot mówi Wam obu, dlaczego nie może wejść. Ma wszystko, co potrafi lazer, także więcej graczy, odliczanie i oglądanie całego meczu. W pokoju, który już jest wspólny, można wybrać tylko mody ze stable. Pokoje założone w stable są na tej samej liście. Do pokoi Tag i z innym warunkiem wygranej wejdzie tylko stable. Wyniki z pokoi zapisują się jak każde inne, a rozegrane mecze są na stronie w [Meczach multiplayer](/matches). Modów TSG!cheat w multi nie ma.

## Training center

W menu wybierz Play, potem Training center. Gra liczy z powtórek, jak trafiasz skoki i streamy, i podpowiada, co trenować. Możesz dodać powtórki z osu!stable na swoim komputerze: wysyłane są same liczby, a powtórki zostają u Ciebie.

- **Plan na dziś** - ćwiczenia z mapami na Twoim poziomie. W każdej kategorii osobno możesz wziąć łatwiejsze, trudniejsze albo inne mapy.
- **Poćwicz, co chcesz** - wybierasz umiejętność, np. skoki, streamy, tech albo czytanie, i mody.

Swoje liczby widzisz tylko Ty, także [na stronie](/training-center).

## Filmy z replayów

Z każdego replaya można zrobić film, w osu!, taiko, catchu i manii: przyciskiem przy wyniku, wrzucając .osr na stronie [Filmy](/videos) albo przez bota na Discordzie (`=render` nagrywa Twój ostatni wynik). Filmy zostają 30 dni.

Żeby wyglądały jak Twoja gra, wybierz **Użyj tego wyglądu w filmach z replayów** w ustawieniach TSG Lazer, w sekcji Skórka. Wysyła to Twój skin i ustawienia, takie jak przyciemnienie, głośność, kursor i prędkość przewijania w osu!mania. Po zmianach w grze naciśnij go jeszcze raz. Wszystko możesz też ustawić na stronie, w [ustawieniach filmów](/videos/settings), a skin dodać tam jako plik .osk, także bez TSG Lazer. Bot używa tego samego skina i ustawień tylko wtedy, gdy masz połączonego Discorda z kontem TSG.

Gdy ta gra jest już nagrana, dostaniesz pytanie, czy chcesz tamten film, czy nowy, na przykład po zmianie ustawień.

## TSG!tilt

Pojedynek na trzy zakryte mapy, z graczem albo z tsgsamą. Kto pierwszy straci nerwy, ten przegrywa. Zasady, karty i duszki są opisane [tutaj](/docs/tilt).

## TSG!cheat

Cheaty włączasz w wyborze modów. Są w osobnej grupie i działają w każdym trybie, każdy ma swój zestaw.

osu!:

- **Aim Assist** - pomaga trafić kursorem w nuty, w kilku rodzajach, i utrzymać się na sliderach. Dokłada tylko tyle, ile brakuje, więc za sliderem dalej musisz iść sam.
- **Relax Cheat** - gra klika za ciebie. To nie jest mod Relax: pp liczy się normalnie.
- **Timewarp** - tempo, w którym grasz, od 0.5x do 2.0x. Nie zmienia pp.
- **AR Changer** - własne AR.
- **Hidden Remover i Flashlight Remover** - mod się liczy, ale widzisz wszystko.

Timewarp, Hidden Remover i Flashlight Remover są też w pozostałych trybach. Do tego:

- **osu!taiko** - Relax Cheat i **Scroll Speed Changer** (własna prędkość nut).
- **osu!catch** - **Auto Dash** (gra sama włącza dash), **Catch Assist** (pomaga łapać: hamulec, magnes albo szerszy talerz) i AR Changer. Magnes wie, gdzie stanąć, żeby złapać też całą ścianę owoców, i pomaga tam zostać, ale dojść musisz sam. AR nie ma dla niego znaczenia. **Catch Guide** pokazuje strzałkami, gdzie zaraz jechać: gdy strzałka spadnie do kreski nad talerzem, czas na ruch. Sam niczego nie rusza, więc dobrze się na nim uczy map.
- **osu!mania** - Relax Cheat: każdy klawisz jest dobry. Możesz ustawić, czy jeden klawisz trafia cały akord.

pp liczy się tak, jakby cheatów nie było. Takie wyniki mają osobne [rankingi](/leaderboard?mode=12) i zakładki na profilu, obok Relax i AutoPilot: **Cheat** i **Cheat + Relax** (cheaty razem ze zwykłym modem Relax). Do zwykłych trybów i medali nie trafiają nigdy. Co trzy miesiące, razem z kwartałem, zaczyna się nowy sezon i te rankingi ruszają od zera, a stare zostają na [stronie sezonów](/seasons/cheat). Zasady są w [regulaminie](/docs/rules#tsgcheat).

## Czego jeszcze nie ma

- W pokojach wspólnych ze stable nie ma modów i ustawień, które zna tylko lazer.
- Playlisty, daily challenge, quick play i ranked play są ukryte, bo taksiegra ich nie ma.

## Coś nie działa?

Błędy gry wysyłają się same i trafiają do admina. Co dokładnie jest w raporcie, opisuje [Prywatność](/docs/privacy#co-serwer-przechowuje). Jeśli chcesz coś dodać, napisz do Python- albo na **python@taksiegra.ovh**.

- **Wynik się nie zapisał** - powód widać w powiadomieniu w grze. Najczęściej mapa na dysku jest inną wersją niż ta na serwerze: pobierz ją jeszcze raz.
- **Linux: Wayland czy XWayland** - widać to w ustawieniach grafiki, pod rendererem. XWayland może dodawać opóźnienie. Żeby gra działała bezpośrednio na Waylandzie, uruchom ją z `SDL_VIDEO_DRIVER=wayland`.
- **„Incorrect credentials”** - użyj konta taksiegra, nie konta z oficjalnego osu!.

---

TSG Lazer jest zrobiony na bazie [osu!](https://github.com/ppy/osu) od ppy i społeczności, na licencji MIT. Nie jest oficjalnym klientem osu!, więc błędów z niego nie zgłaszaj do ppy.
