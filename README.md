# Tandoor2Bring

Android app that connects [Tandoor Recipes](https://tandoor.dev) with the [Bring!](https://www.getbring.com) shopping list. Free and open source (MIT).

*Deutsche Version weiter unten.*

## Features

1. **Recipe search with suggestions** – matching recipes from your own Tandoor instance are suggested as you type.
2. **Choose servings** – selected recipes can be scaled before adding them.
3. **Tandoor shopping list** – selected recipes are added to the Tandoor shopping list. Swipe down to refresh: every open item on the list is shown, including items added directly in Tandoor or via the meal plan.
4. **Transfer to Bring!** – every ingredient on the Tandoor shopping list is written to the Bring! list individually, with a note like `500 g for Lasagne`. The transferred Tandoor entries are then deleted. A single failed item doesn't block the rest, and only successfully transferred entries are deleted, so nothing is duplicated on a retry.
5. **Share setup** – export all credentials as a code and send it via any messenger; on another phone, “Import from clipboard” sets the app up in one tap.
6. **Languages** – English, German, French and Italian. Pick one under *Settings → Language* (on Android 13+ also in the system app settings).

## Installation

Download the latest APK from [Releases](../../releases/latest) and install it (allow installs from unknown sources). Later versions install over the existing one; your settings are kept.

## Setup

The settings screen opens on first launch:

| Field | Value |
|---|---|
| Tandoor URL | e.g. `https://recipes.example.com` |
| API token | Create one in Tandoor under **Settings → API** with scope **read write**. A read-only token is *not* enough, since the app needs to fill and clear the shopping list. |
| Bring! email / password | Your normal Bring! credentials |

**“Test Bring! login & load lists”** verifies the login and lets you pick the target list (defaults to your main Bring! list).

Credentials stay on the device only (app-private storage, token and password encrypted with an Android Keystore key). The app talks to nothing but your Tandoor server and the Bring! API.

## Building

- **Android Studio:** open the project and run it. If the Gradle wrapper is missing, run `gradle wrapper --gradle-version 8.10.2` once.
- **GitHub Actions:** every push and pull request builds a debug APK (artifact `tandoor2bring-debug`). Pushing a `v*` tag creates a release.

Official release APKs are signed with a key stored as the Actions secret `KEYSTORE_B64`. Builds without it (forks, local builds) use the standard Android debug key, so they can only be installed after uninstalling an official build.

## Tech

- Kotlin + Jetpack Compose (Material 3), minSdk 26 (Android 8.0)
- Tandoor REST API: `GET /api/recipe/?query=…`, `PUT /api/recipe/{id}/shopping/`, `GET/DELETE /api/shopping-list-entry/`
- Bring!: unofficial API (`api.getbring.com`), the same one Home Assistant uses. Bring! has no official public API – changes on their end can break the transfer. Transient errors (network, 5xx, 429) are retried automatically.

## Notes

- Tandoor entries already checked off are not transferred.
- After a transfer, the app deletes all open entries on the Tandoor shopping list that were actually transferred (including manually added ones) – the Tandoor list acts as a staging buffer.
- The unit `-` (often used as a placeholder in Tandoor) is left out of the Bring! note.

## Contributing

Issues and pull requests are welcome – including new translations: copy `app/src/main/res/values/strings.xml` to `values-<language>/strings.xml`, translate it, and add the language to `res/xml/locales_config.xml` and `AppLanguages` in `Localization.kt`.

## Disclaimer

Not affiliated with Tandoor or Bring! Labs AG. “Bring!” is a trademark of its respective owner.

## License

[MIT](LICENSE)

---

# Tandoor2Bring – Deutsch

Android-App, die [Tandoor Recipes](https://tandoor.dev) mit der [Bring!](https://www.getbring.com)-Einkaufsliste verbindet. Kostenlos und Open Source (MIT).

## Funktionen

1. **Rezeptsuche mit Vorschlägen** – beim Tippen werden passende Rezepte aus der eigenen Tandoor-Instanz vorgeschlagen.
2. **Portionen wählen** – ausgewählte Rezepte lassen sich vor dem Übernehmen skalieren.
3. **Tandoor-Einkaufsliste** – die ausgewählten Rezepte werden auf die Tandoor-Einkaufsliste gesetzt. Nach unten wischen aktualisiert: Angezeigt werden alle offenen Artikel, auch die direkt in Tandoor oder über den Essensplan hinzugefügten.
4. **Übertragung zu Bring!** – alle Zutaten der Tandoor-Einkaufsliste werden einzeln in die Bring!-Liste geschrieben, jeweils mit einer Notiz wie `500 g für Lasagne`. Anschließend werden die übertragenen Einträge in Tandoor gelöscht. Ein einzelner fehlgeschlagener Artikel blockiert nicht die übrigen, und es werden nur tatsächlich übertragene Einträge gelöscht – bei einem erneuten Versuch landet nichts doppelt.
5. **Einrichtung teilen** – alle Zugangsdaten als Code exportieren und per Messenger verschicken; auf einem anderen Handy richtet „Aus Zwischenablage importieren“ die App mit einem Tipp ein.
6. **Sprachen** – Deutsch, Englisch, Französisch und Italienisch. Auswahl unter *Einstellungen → Sprache* (ab Android 13 auch in den System-Einstellungen der App).

## Installation

Die neueste APK unter [Releases](../../releases/latest) herunterladen und installieren (Installation aus unbekannten Quellen erlauben). Neuere Versionen lassen sich einfach drüberinstallieren, die Einstellungen bleiben erhalten.

## Einrichtung

Beim ersten Start öffnet sich der Einstellungs-Bildschirm:

| Feld | Wert |
|---|---|
| Tandoor-URL | z. B. `https://rezepte.example.com` |
| API-Token | In Tandoor unter **Einstellungen → API** einen Token mit Scope **read write** erstellen. Ein reiner Read-Token reicht *nicht*, da die App die Einkaufsliste befüllen und leeren muss. |
| Bring!-E-Mail / Passwort | Die normalen Bring!-Zugangsdaten |

Mit **„Bring!-Login testen & Listen laden“** wird der Login geprüft und die Ziel-Liste ausgewählt (Standard: die Bring!-Hauptliste).

Die Zugangsdaten bleiben ausschließlich auf dem Gerät (App-privater Speicher, Token und Passwort mit einem Android-Keystore-Schlüssel verschlüsselt). Die App kommuniziert nur mit deinem Tandoor-Server und der Bring!-API.

## Selbst bauen

- **Android Studio:** Projekt öffnen und starten. Falls der Gradle-Wrapper fehlt, einmalig `gradle wrapper --gradle-version 8.10.2` ausführen.
- **GitHub Actions:** Jeder Push und Pull Request baut eine Debug-APK (Artifact `tandoor2bring-debug`). Ein `v*`-Tag erstellt ein Release.

Die offiziellen Release-APKs sind mit einem Schlüssel signiert, der als Actions-Secret `KEYSTORE_B64` hinterlegt ist. Builds ohne ihn (Forks, lokale Builds) verwenden den normalen Android-Debug-Schlüssel und lassen sich erst nach Deinstallation einer offiziellen Version installieren.

## Hinweise

- Bereits abgehakte Tandoor-Einträge werden nicht übertragen.
- Nach der Übertragung löscht die App alle offenen, tatsächlich übertragenen Einträge der Tandoor-Einkaufsliste (auch manuell hinzugefügte) – die Tandoor-Liste dient als Zwischenpuffer.
- Die Einheit `-` (in Tandoor oft als Platzhalter verwendet) wird in der Bring!-Notiz weggelassen.

## Mitmachen

Issues und Pull Requests sind willkommen – auch neue Übersetzungen: `app/src/main/res/values/strings.xml` nach `values-<sprache>/strings.xml` kopieren, übersetzen und die Sprache in `res/xml/locales_config.xml` sowie `AppLanguages` in `Localization.kt` ergänzen.

## Haftungsausschluss

Kein offizielles Projekt von Tandoor oder der Bring! Labs AG. „Bring!“ ist eine Marke des jeweiligen Inhabers.

## Lizenz

[MIT](LICENSE)
