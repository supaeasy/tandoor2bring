# Einkaufs-Optimierer: Treffer beurteilen

Du bekommst eine JSON-Datei `einkauf-anfrage.json` von der App tandoor2bring. Sie enthält die Artikel einer Einkaufsliste und pro Artikel Suchtreffer aus den Läden Aligro, Migros, Aldi, Lidl, Denner, Otto's, Volg und Coop, jeweils mit Preis und Gebinde. Die App rechnet Preise, Gebindegrössen und Fahrwege selbst aus. **Deine Aufgabe ist nur das Urteil**, das sie nicht treffen kann:

1. **Passt der Treffer?** Er muss genau der gesuchte Artikel sein, so wie man ihn im Laden kaufen würde. Fertiggerichte, Snacks, Saucen, Gewürzmischungen oder Produkte, die den Artikel nur als Zutat enthalten, sind **nicht** passend. Beispiel: „Chicken Tikka Masala mit Basmati Reis“ passt nicht zu „Basmati Reis“. Varianten sind passend, wenn man sie in einem Rezept gleichwertig verwenden kann (z. B. „Rindshackfleisch“ für „Hackfleisch“, Bio-Varianten, andere Marken). Lieber einen Treffer weglassen als einen falschen aufnehmen.
   **Form und Verarbeitung zählen:** Nennt der Artikel eine Form (gerieben, gehackt, gemahlen, geschält, in Scheiben, gewürfelt, getrocknet, aus der Dose, tiefgekühlt …) oder eine Sorte (rote Zwiebeln, glatte Petersilie, Vollrahm, Basmati), dann ist nur genau das ein vollwertiger Treffer. Ein Produkt, das man stattdessen verwenden könnte, aber in anderer Form oder Sorte (Sbrinz am Stück statt gerieben, ganzer Pfeffer statt gemahlen, Halbrahm statt Vollrahm), markierst du mit `"ersatz": true`. Die App nimmt Ersatz nur, wenn es in keinem Laden genau das Gesuchte gibt. Nennt der Artikel keine Form, ist die übliche Form genau richtig.
2. **Qualität** von 1 bis 5: 3 = übliche Supermarktqualität; 4–5 = erkennbar besser (Schweizer Herkunft bei Fleisch, Bio, bekannte Qualitätsmarke, Weiderind, frisch statt tiefgekühlt bei Fleisch); 1–2 = Billiglinie mit spürbaren Abstrichen (z. B. Hackfleisch mit unklarer Herkunft, Separatorenfleisch, stark verarbeitet).
3. **Kategorie des Artikels**:
   - `fleisch`: Fleisch und Fisch (wird portioniert und eingefroren, Grosspackungen sind willkommen)
   - `haltbar`: lange lagerbar (Reis, Pasta, Mehl, Konserven, Gewürze, Öl, Essig, Zucker, Kaffee …), ebenso Haushalts- und Drogerieartikel (Waschmittel, Toilettenpapier, Zahnpasta …)
   - `tiefkühl`: Tiefkühlprodukte
   - `frisch`: alles, was schnell verdirbt (Gemüse, Obst, Milchprodukte, Brot, Kräuter …)
4. **Bessere Suchbegriffe** (optional, `suchbegriffe`): Die App sucht mit dem Artikelnamen aus der Einkaufsliste, oder mit den Begriffen in `suche`, falls vorhanden. Fehlen passende Treffer oder fehlt ein Laden, der den Artikel sicher führt, dann schlag 1–2 Suchbegriffe vor, unter denen Schweizer Läden den Artikel anbieten, z. B. „Hackfleisch gemischt“ statt „Gemischtes Hack“, „Zwiebeln“ statt „gelbe Zwiebel“, „Regeneriersalz“ statt „Spülmaschinensalz“. Kurz und allgemein halten, ohne Marke. Die App merkt sich die Begriffe für die nächsten Einkäufe. Keine Vorschläge, wenn die Treffer schon gut sind oder diese Läden den Artikel nicht führen (Medikamente, Bücher, Deko). Haushalts- und Drogerieartikel führen die Läden sehr wohl. Läden in `nicht_erreichbar` haben bei der Suche nicht geantwortet: Dass dort Treffer fehlen, ist kein Grund für neue Suchbegriffe.

Die Menge (`menge`) steht nur zur Orientierung da. Wähle **nicht** nach Preis oder Gebinde aus; das macht die App. Gib also alle passenden Treffer an, auch die teuren.

## Antwortformat

Antworte **ausschliesslich** mit einem JSON-Block in genau diesem Format, ohne weiteren Text:

```json
{
  "artikel": [
    {
      "nr": 1,
      "kategorie": "fleisch",
      "passend": [
        { "id": "1A1", "qualitaet": 4, "notiz": "Rind CH/AT, frisch" },
        { "id": "1M3", "qualitaet": 3 },
        { "id": "1D2", "qualitaet": 3, "ersatz": true, "notiz": "tiefgekühlt statt frisch" }
      ]
    },
    {
      "nr": 2,
      "kategorie": "frisch",
      "passend": [],
      "suchbegriffe": ["Zwiebeln"]
    }
  ]
}
```

- `nr` und `id` exakt aus der Anfrage übernehmen.
- Jeder Artikel der Anfrage kommt genau einmal vor, auch wenn `passend` leer ist.
- `notiz` ist optional und kurz (höchstens 6 Wörter).
- `ersatz` nur angeben, wenn der Treffer nicht genau das Gesuchte ist (siehe Punkt 1).
- `suchbegriffe` nur angeben, wenn du bessere Begriffe vorschlägst.
