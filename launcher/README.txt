Lekki ekran glowny dla Mortal T1 (pl.tvhome.launcher), 2026-12-08.
Bez tapet, bez sieci, bez uslug w tle. Kod: src/pl/tvhome/launcher/MainActivity.java.

Budowanie:            ./build.sh            -> build/home.apk
Budowanie+instalacja: ./build.sh install [ip:port]   (domyslnie 192.168.1.100:2025)
  - ustawia go jako ekran glowny, wylacza launcher Google TV i jego rekomendacje
Powrot do Google TV:  ../debloat/restore.sh

Pilot: OK = uruchom; przytrzymaj OK albo Menu = ulubione / kolejnosc / ukryj / informacje / odinstaluj;
Wstecz albo Home na ekranie glownym = powrot na gore.
Ukryte aplikacje (domyslnie Media Center) i systemowe aplikacje telefonowe sa pod przyciskiem
"Pokaz ukryte i systemowe" na dole; tam "Przywroc na ekran glowny". Ukrycie nie wylacza aplikacji.
Domyslne ulubione (gdy brak zapisanych): SmartTube, Sklep Play, Ustawienia.
UWAGA: release.keystore podpisuje aktualizacje - nie kasuj (inaczej trzeba odinstalowac przed instalacja).
Narzedzia: JDK ~/.local/share/jdk/jdk-21.0.13.1+2, SDK ~/Android/Sdk (build-tools 35, android-35).
