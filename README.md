# BosyEpet (Paper 1.21.4, Java 21)

## Budowanie
Po wrzuceniu na GitHub: zakładka Actions → build → pobierz artefakty `plugin` i `resourcepack`.

## Instalacja
1. Wrzuć jar do `plugins/` i zrestartuj serwer.
2. Resource pack: pobrany `resourcepack.zip` (pack.mcmeta musi być na wierzchu zipa) daj graczom
   albo wystaw pod bezpośrednim linkiem i wpisz go w `config.yml` (`resource-pack-url`).

## Komenda
`/epet give <gracz> <smak|all>` (OP)

## Smaki (cooldown 90 s na każdy smak osobno)
- truskawka: gracze w 6 kratkach stoją 2,5 s
- mieta: spowolnienie graczy na 5 s
- winogrono: miesza hotbar
- arbuz: podbicie, blokada niszczenia 3 s, pajęczyna, ciemność i wolne chodzenie 5 s
- cytryna: Szybkość II 15 s, Siła II 10 s
- jagoda: znikasz ze zbroją na 3 s, kopia (armor stand) biegnie w losową stronę

Efekty na innych działają tylko w światach z włączonym PvP.
Uprawnienie `epet.bypass` chroni przed efektami.

## Wkłady, strefy, Sakura
- pełny e-pet = 5 użyć; kucnij + prawy przycisk dolewa z wkładu tego samego smaku
- /wklady - sklep (płatność forsą z BosyBoard; 500$, Sakura 2000$; zmiana: /wklady cena)
- /epet strefa pos1 | pos2 | dodaj <nazwa> | usun <nazwa> | lista
- /epet give <gracz> sakura - legendarny (np. jako komenda w nagrodzie z bossa)
