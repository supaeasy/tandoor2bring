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
