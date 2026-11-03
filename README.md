# Tandoor2Bring

Android app that connects [Tandoor Recipes](https://tandoor.dev) with the [Bring!](https://www.getbring.com) shopping list.

## Features

1. **Recipe search with suggestions** – matching recipes from your own Tandoor database are suggested as you type.
2. **Choose servings** – selected recipes can be scaled before adding them.
3. **Tandoor shopping list** – selected recipes are added to the Tandoor shopping list.
4. **Transfer to Bring!** – every ingredient on the Tandoor shopping list is written to the Bring! list individually, each with a note like `amount – für [recipe]` (which recipe it belongs to, including recipes added via the Tandoor meal plan). The Tandoor entries are then deleted - a single failed item doesn't block the rest, and only successfully transferred entries get deleted, so nothing is duplicated on a retry.

## Setup

The settings screen opens automatically on first launch:

| Field | Value |
|---|---|
| Tandoor URL | e.g. `https://rezepte.example.com` |
| API token | Create one in Tandoor under **Settings → API** with scope **read write**. A read-only token is *not* enough, since the app needs to fill and clear the shopping list. |
| Bring! email / password | Your normal Bring! credentials |

**"Test Bring! login & load lists"** verifies the login and lets you pick the target list (defaults to your main Bring! list).

All credentials stay on the device only (app-private storage, token and password encrypted with an Android Keystore key) and are never part of this repository.

## Getting an APK

**Without a local build setup:** GitHub Actions builds a debug APK on every push. Under **Actions → Build APK → (latest run) → Artifacts**, download `tandoor2bring-debug`, unzip it, and install the APK on your phone (allow installs from unknown sources).

**With Android Studio:** Open the project, wait for Gradle sync, then `Run` or `Build → Build APK`. If the Gradle wrapper is missing, run `gradle wrapper --gradle-version 8.10.2` once.

## Tech

- Kotlin + Jetpack Compose (Material 3), minSdk 26 (Android 8.0)
- Tandoor REST API: `GET /api/recipe/?query=…`, `PUT /api/recipe/{id}/shopping/`, `GET/DELETE /api/shopping-list-entry/`
- Bring!: unofficial API (`api.getbring.com`), the same one Home Assistant uses. Bring! has no official public API - changes on their end can break the transfer. Transient errors (network issues, 5xx, 429) are retried automatically with a short delay.

## Notes

- Tandoor entries already checked off are not transferred.
- After a successful transfer, the app deletes **all** open entries on the Tandoor shopping list that were actually transferred (including manually added ones) - the Tandoor list acts as a pure staging buffer here.

## Shopping optimizer (personal build only)

The cart icon opens **"Einkauf optimieren"**: for every item on the Bring! list the app searches Aligro, Migros, Aldi, Lidl, Denner, Otto's, Volg and Coop, has an LLM judge which hits really match (and their quality and whether the item is meat, shelf-stable, frozen or fresh), then picks the cheapest combination of shops including driving time and writes the result back as the Bring! note, e.g. `① Aligro: Rinds-Hackfleisch 1 Kg 8 mm, 1 kg, 16.40 | 500 g für Bolognese`.

- Prices: Aligro product pages (regular prices are hidden for private customers but present in the page source), Migros web shop API, Aldi Suisse product API, Lidl search API (current offers) plus the regular range from sortiment.lidl.ch (product list from its sitemap, prices from the product pages), Denner product search (part of the range online, regular and promo prices), Otto's shop API api.ottos.ch (groceries, household and drugstore; furniture and clothing are skipped), Volg online shop volgshop.ch (WooCommerce store API, full range incl. fresh produce; online prices, usually the same as in the stores), Coop offers via aktionis.ch (coop.ch blocks automated access, which is respected).
- Rules: shelf-stable goods and meat may be bought in bigger packs when the per-kilo price is lower; meat prefers Aligro (bonus, configurable); fresh goods prefer matching pack sizes; an extra shop only pays off when it saves more than its driving and shopping time at the configured hourly rate (default CHF 30/h).
- Transparency: the result shows the next-best shop combinations with their extra cost, each shop on its own compared with the tour over the same items, and for each item a cheaper offer outside the tour, if there is one. "Analyse-Daten teilen" exports all hits plus the LLM verdict as JSON. Note that Aldi and Denner only publish part of their range online (Aldi hardly any fresh produce).
- LLM: either your own server with an OpenAI-compatible API (e.g. Qwen on vLLM, Ollama or LM Studio; URL, model and API key in the settings, key stored encrypted) - then "Einkauf optimieren" does everything in one tap, including a second search round with better search terms - or manually via a Claude Cowork project: "Anfrage an Claude teilen" shares `einkauf-anfrage.json`, the project instructions are [`app/src/main/assets/judge-prompt.md`](app/src/main/assets/judge-prompt.md) ("Anweisung kopieren"), and Claude's JSON answer is pasted back with "Antwort aus Zwischenablage einfügen". The server must be reachable via https (Android blocks plain http).
- Search terms: the shops are searched with the Bring! item name. When the hits are poor, the LLM can suggest better terms (e.g. "Hackfleisch gemischt" for "Gemischtes Hack"); the app remembers them per item and "Mit besseren Suchbegriffen neu sammeln" searches again. If no hit of a shop contains all search words, the app tries up to three more variants: noun first with the adjective in base form ("Sbrinz gerieben" for "geriebener Sbrinz"), nouns only, singular/plural. Hits with all words go first. A search catalog (`app/src/main/assets/search-catalog.json`), built once from all ingredients of the Tandoor instance plus common household items, gives per shop the term that finds the product ("Pouletbrust" for "Hähnchenbrust", "Reibkäse Sbrinz" at Migros) or notes that the shop does not carry it; if a catalog term stops finding anything, the app falls back to the normal search. The LLM marks products in a different form or variety as substitutes (block of Sbrinz instead of grated); they are only used when no shop has the exact product. Offer feeds (Lidl, aktionis.ch) are filtered by the search words; Lidl offers that start later or only apply outside German-speaking Switzerland are skipped.
- Driving times: OSRM demo server, addresses geocoded via OpenStreetMap Nominatim (start Uster and nearby branches preset, editable in the settings).
- The Play Store flavor does not contain the optimizer.

---

# Tandoor2Bring - Deutsch

Android-App, die [Tandoor Recipes](https://tandoor.dev) mit der [Bring!](https://www.getbring.com)-Einkaufsliste verbindet.

## Funktionen

1. **Rezeptsuche mit Vorschlägen** – beim Tippen werden passende Rezepte aus der eigenen Tandoor-Datenbank vorgeschlagen.
2. **Portionen wählen** – ausgewählte Rezepte lassen sich vor dem Übernehmen skalieren.
3. **Tandoor-Einkaufsliste** – die ausgewählten Rezepte werden auf die Tandoor-Einkaufsliste gesetzt.
4. **Übertragung zu Bring!** – alle Zutaten der Tandoor-Einkaufsliste werden einzeln in die Bring!-Liste geschrieben, jeweils mit der Notiz `Menge – für [Rezept]` (auch für Rezepte, die über den Tandoor-Essensplan hinzugefügt wurden). Anschließend werden die Einträge in Tandoor gelöscht – ein einzelner fehlgeschlagener Artikel blockiert nicht die übrigen, und es werden nur die tatsächlich übertragenen Einträge gelöscht, sodass bei einem erneuten Versuch nichts doppelt landet.

## Einrichtung

Beim ersten Start öffnet sich der Einstellungs-Bildschirm:

| Feld | Wert |
|---|---|
| Tandoor-URL | z. B. `https://rezepte.example.com` |
| API-Token | In Tandoor unter **Einstellungen → API** einen Token mit Scope **read write** erstellen. Ein reiner Read-Token reicht *nicht*, da die App die Einkaufsliste befüllen und leeren muss. |
| Bring!-E-Mail / Passwort | Die normalen Bring!-Zugangsdaten |

Mit **„Bring!-Login testen & Listen laden"** wird der Login geprüft und die Ziel-Liste ausgewählt (Standard: die Bring!-Hauptliste).

Alle Zugangsdaten bleiben ausschließlich lokal auf dem Gerät (App-privater Speicher, Token und Passwort verschlüsselt mit einem Android-Keystore-Schlüssel) und sind nicht Teil dieses Repositories.

## APK bekommen

**Ohne lokale Build-Umgebung:** Bei jedem Push baut GitHub Actions automatisch eine Debug-APK. Unter **Actions → Build APK → (letzter Lauf) → Artifacts** die Datei `tandoor2bring-debug` herunterladen, entpacken und die APK auf dem Handy installieren (Installation aus unbekannten Quellen erlauben).

**Mit Android Studio:** Projekt öffnen, Gradle-Sync abwarten, `Run` bzw. `Build → Build APK`. Falls der Gradle-Wrapper fehlt, einmalig `gradle wrapper --gradle-version 8.10.2` ausführen.

## Technik

- Kotlin + Jetpack Compose (Material 3), minSdk 26 (Android 8.0)
- Tandoor-REST-API: `GET /api/recipe/?query=…`, `PUT /api/recipe/{id}/shopping/`, `GET/DELETE /api/shopping-list-entry/`
- Bring!: inoffizielle API (`api.getbring.com`), wie sie auch von Home Assistant genutzt wird. Bring! bietet keine offizielle öffentliche API – Änderungen seitens Bring! können die Übertragung brechen. Vorübergehende Fehler (Netzwerk, 5xx, 429) werden automatisch mit kurzer Pause wiederholt.

## Hinweise

- Bereits abgehakte Tandoor-Einträge werden nicht übertragen.
- Die App löscht nach erfolgreicher Übertragung **alle** offenen, tatsächlich übertragenen Einträge der Tandoor-Einkaufsliste (auch manuell hinzugefügte) – die Tandoor-Liste dient hier als reiner Zwischenpuffer.

## Einkaufs-Optimierer (nur persönliche Variante)

Das Einkaufswagen-Symbol öffnet **„Einkauf optimieren“**: Für jeden Artikel der Bring!-Liste sucht die App bei Aligro, Migros, Aldi, Lidl, Denner, Otto's, Volg und Coop. Ein LLM beurteilt, welche Treffer wirklich passen (dazu Qualität und Kategorie: Fleisch, haltbar, tiefgekühlt oder frisch). Danach wählt die App die günstigste Kombination von Läden, Fahrzeit eingerechnet, und schreibt das Ergebnis als Notiz zurück in Bring!, z. B. `① Aligro: Rinds-Hackfleisch 1 Kg 8 mm, 1 kg, 16.40 | 500 g für Bolognese`.

- Preise: Aligro-Produktseiten (Normalpreise sind für Privatkunden ausgeblendet, stehen aber im Quelltext), Migros-Webshop-API, Aldi-Suisse-Produkt-API, Lidl-Such-API (aktuelle Aktionen) plus Normalsortiment von sortiment.lidl.ch (Produktliste aus der Sitemap, Preise von den Produktseiten), Denner-Produktsuche (Teil des Sortiments online, Normal- und Aktionspreise), Otto's-Shop-API api.ottos.ch (Lebensmittel, Haushalt und Drogerie; Möbel und Kleider fallen weg), Volg-Onlineshop volgshop.ch (WooCommerce-Store-API, ganzes Sortiment inkl. Frischware; Onlinepreise, in der Regel gleich wie in den Filialen), Coop-Aktionen über aktionis.ch (coop.ch sperrt automatisierte Zugriffe, das wird respektiert).
- Regeln: Haltbares und Fleisch dürfen in grösseren Gebinden gekauft werden, wenn der Kilopreis tiefer ist. Fleisch bevorzugt Aligro (Bonus, einstellbar). Bei Frischware hat die passende Gebindegrösse Vorrang. Ein zusätzlicher Laden lohnt sich nur, wenn er mehr spart, als Fahrt und Einkauf zum eingestellten Stundenansatz kosten (Standard CHF 30/h).
- Nachvollziehbar: Das Ergebnis zeigt die nächstbesten Laden-Kombinationen mit ihren Mehrkosten, jeden Laden einzeln im Vergleich zur Tour über dieselben Artikel und pro Artikel ein günstigeres Angebot ausserhalb der Tour, falls es eines gibt. „Analyse-Daten teilen“ exportiert alle Treffer samt LLM-Urteil als JSON. Aldi und Denner zeigen online nur einen Teil ihres Sortiments (Aldi kaum Frischware).
- LLM: entweder ein eigener Server mit OpenAI-kompatibler Schnittstelle (z. B. Qwen auf vLLM, Ollama oder LM Studio; Adresse, Modell und API-Key in den Einstellungen, der Key wird verschlüsselt gespeichert). Dann erledigt „Einkauf optimieren“ alles mit einem Tipp, inklusive einer zweiten Suchrunde mit besseren Suchbegriffen. Oder manuell über ein Claude-Cowork-Projekt: „Anfrage an Claude teilen“ schickt `einkauf-anfrage.json`, die Projektanweisung ist [`app/src/main/assets/judge-prompt.md`](app/src/main/assets/judge-prompt.md) („Anweisung kopieren“), Claudes JSON-Antwort wird mit „Antwort aus Zwischenablage einfügen“ zurückgeholt. Der Server muss über https erreichbar sein, Android blockiert unverschlüsseltes http.
- Suchbegriffe: Gesucht wird mit dem Artikelnamen aus Bring!. Sind die Treffer schlecht, kann das LLM bessere Begriffe vorschlagen (z. B. „Hackfleisch gemischt“ statt „Gemischtes Hack“). Die App merkt sich diese pro Artikel, „Mit besseren Suchbegriffen neu sammeln“ sucht damit erneut. Enthält kein Treffer eines Ladens alle Suchwörter, probiert die App bis zu drei weitere Varianten: Nomen vorne mit Adjektiv in Grundform („Sbrinz gerieben“ statt „geriebener Sbrinz“), nur die Nomen, Ein-/Mehrzahl. Treffer mit allen Wörtern kommen zuerst. Ein Suchbegriff-Katalog (`app/src/main/assets/search-catalog.json`), einmal aus allen Zutaten der Tandoor-Instanz und gängigen Haushaltsartikeln erstellt, nennt pro Laden den Begriff, unter dem er das Produkt führt („Pouletbrust“ statt „Hähnchenbrust“, bei Migros „Reibkäse Sbrinz“), oder dass er es nicht führt. Findet ein Katalog-Begriff nichts mehr, sucht die App wie gewohnt. Das LLM markiert Produkte in anderer Form oder Sorte als Ersatz (Sbrinz am Stück statt gerieben); Ersatz zählt nur, wenn kein Laden genau das Gesuchte hat. Aktions-Feeds (Lidl, aktionis.ch) werden nach den Suchwörtern gefiltert. Lidl-Angebote, die erst später gelten oder nur ausserhalb der Deutschschweiz, fallen weg.
- Fahrzeiten: OSRM-Demo-Server, Adressen über OpenStreetMap Nominatim (Start Uster und nahe Filialen voreingestellt, in den Einstellungen änderbar).
- Die Play-Store-Variante enthält den Optimierer nicht.
