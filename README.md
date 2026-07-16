# Tandoor2Bring

Android-App, die [Tandoor Recipes](https://tandoor.dev) mit der [Bring!](https://www.getbring.com)-Einkaufsliste verbindet.

## Funktionen

1. **Rezeptsuche mit Vorschlägen** – beim Tippen werden passende Rezepte aus der eigenen Tandoor-Datenbank vorgeschlagen.
2. **Portionen wählen** – ausgewählte Rezepte lassen sich vor dem Übernehmen skalieren.
3. **Tandoor-Einkaufsliste** – die ausgewählten Rezepte werden auf die Tandoor-Einkaufsliste gesetzt.
4. **Übertragung zu Bring!** – alle Zutaten der Tandoor-Einkaufsliste werden in die Bring!-Liste geschrieben, jeweils mit der Notiz `Menge – für [Rezept]`. Anschließend werden die Einträge in Tandoor gelöscht.

Gleiche Zutaten aus mehreren Rezepten werden zu einem Bring!-Artikel zusammengefasst (Bring! führt pro Artikel nur einen Eintrag); die Notizen werden dabei kombiniert.

## Einrichtung

Beim ersten Start öffnet sich der Einstellungs-Bildschirm:

| Feld | Wert |
|---|---|
| Tandoor-URL | z. B. `https://rezepte.example.com` |
| API-Token | In Tandoor unter **Einstellungen → API** einen Token mit Scope **read write** erstellen. Ein reiner Read-Token reicht *nicht*, da die App die Einkaufsliste befüllen und leeren muss. |
| Bring!-E-Mail / Passwort | Die normalen Bring!-Zugangsdaten |

Mit **„Bring!-Login testen & Listen laden"** wird der Login geprüft und die Ziel-Liste ausgewählt (Standard: die Bring!-Hauptliste).

Alle Zugangsdaten bleiben ausschließlich lokal auf dem Gerät (App-privater Speicher) und sind nicht Teil dieses Repositories.

## APK bekommen

**Ohne lokale Build-Umgebung:** Bei jedem Push baut GitHub Actions automatisch eine Debug-APK. Unter **Actions → Build APK → (letzter Lauf) → Artifacts** die Datei `tandoor2bring-debug` herunterladen, entpacken und die APK auf dem Handy installieren (Installation aus unbekannten Quellen erlauben).

**Mit Android Studio:** Projekt öffnen, Gradle-Sync abwarten, `Run` bzw. `Build → Build APK`. Falls der Gradle-Wrapper fehlt, einmalig `gradle wrapper --gradle-version 8.10.2` ausführen.

## Technik

- Kotlin + Jetpack Compose (Material 3), minSdk 26 (Android 8.0)
- Tandoor-REST-API: `GET /api/recipe/?query=…`, `PUT /api/recipe/{id}/shopping/`, `GET/DELETE /api/shopping-list-entry/`
- Bring!: inoffizielle API (`api.getbring.com`), wie sie auch von Home Assistant genutzt wird. Bring! bietet keine offizielle öffentliche API – Änderungen seitens Bring! können die Übertragung brechen.

## Hinweise

- Bereits abgehakte Tandoor-Einträge werden nicht übertragen.
- Die App löscht nach erfolgreicher Übertragung **alle** offenen Einträge der Tandoor-Einkaufsliste (auch manuell hinzugefügte) – die Tandoor-Liste dient hier als reiner Zwischenpuffer.
