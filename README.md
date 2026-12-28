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
- jagoda: niewidzialność 6 s (zbroja zostaje widoczna)

Efekty na innych działają tylko w światach z włączonym PvP.
Uprawnienie `epet.bypass` chroni przed efektami.
