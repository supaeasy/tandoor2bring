# Tandoor2Bring im Google Play Store veröffentlichen

Die App hat zwei Varianten (Product Flavors):

| Variante | App-ID | Verhalten |
|---|---|---|
| `personal` | `ch.wolffson.tandoor2bring` | Unbegrenzt, für den Eigengebrauch (GitHub-Releases) |
| `play` | `ch.wolffson.tandoor2bring.play` | 30 Gratis-Übertragungen, danach einmaliger In-App-Kauf `unlimited_transfers` |

Jeder CI-Lauf baut das Play-Store-Paket automatisch mit: **Actions → Build APK → Artifact `tandoor2bring-play-release-aab`** (App Bundle, `.aab` — das Format, das der Play Store verlangt).

## 1. Google-Play-Console-Konto anlegen

1. https://play.google.com/console öffnen und mit einem Google-Konto anmelden.
2. Entwicklerkonto erstellen (einmalig 25 USD Gebühr). Als Privatperson registrieren dauert die Identitätsprüfung meist 1–2 Tage.
3. Wichtig seit 2024: Für persönliche Konten verlangt Google **mindestens 12 Tester über mindestens 14 Tage** in einem geschlossenen Test, bevor eine App in Produktion gehen darf. Das solltest du einplanen.

## 2. App anlegen

1. In der Console: **App erstellen** → Name „Tandoor2Bring", Sprache Deutsch, Typ „App", kostenlos.
   (Die App selbst bleibt kostenlos — bezahlt wird nur der In-App-Kauf.)
2. Die Fragen im Bereich **App-Inhalte** beantworten:
   - Datenschutzerklärung: URL nötig. Inhalt: Die App speichert Zugangsdaten nur lokal, sendet Daten nur an den eigenen Tandoor-Server und an Bring!. (Kann z. B. als GitHub Pages-Seite oder Gist gehostet werden.)
   - Datensicherheit: „Daten werden nicht an Dritte weitergegeben"; Zugangsdaten werden lokal gespeichert; Übertragung verschlüsselt (HTTPS).
   - Zielgruppe: 18+ oder „Alle" ohne Kinder-Ausrichtung.
   - Werbung: keine.

## 3. Signierung & erstes Bundle hochladen

1. Bei der ersten Veröffentlichung **Play App Signing** aktivieren (Standard): Google verwaltet den App-Signaturschlüssel, dein hochgeladenes Bundle ist mit dem „Upload-Key" signiert.
2. Das CI signiert die AAB mit `signing/debug.keystore` (Alias `tandoor2bring`, Passwort `android`) — dieser Schlüssel wird damit dein Upload-Key. Das funktioniert, aber: **Wer Zugriff auf das Repo hat, hat den Upload-Key.** Solange das Repo privat ist, ist das okay; bei Veröffentlichung des Repos vorher in der Play Console einen Upload-Key-Wechsel beantragen.
3. **Testen → Interner Test → Neues Release**: die `.aab` aus dem CI-Artifact hochladen. Interner Test ist sofort und ohne Review für bis zu 100 Tester verfügbar.

## 4. In-App-Produkt anlegen

1. **Monetarisierung → Produkte → In-App-Produkte → Produkt erstellen**
2. Produkt-ID: exakt `unlimited_transfers` (so heißt es im Code, `FeatureGate.PRODUCT_ID`)
3. Name: „Unbegrenzte Übertragungen", Beschreibung: „Schaltet unbegrenzte Rezeptübertragungen zu Bring! frei."
4. Preis: 20 CHF festlegen; die Console rechnet in andere Währungen um. Danach die Preise für EUR und USD manuell auf glatte 20,00 € / 20,00 $ setzen (Preisvorlage bzw. Länderpreise bearbeiten).
5. Produkt **aktivieren**.

Hinweis: In-App-Produkte lassen sich erst anlegen, nachdem ein Bundle mit der Billing-Berechtigung hochgeladen wurde (Schritt 3) — die Reihenfolge oben passt also.

## 5. Kauf testen

1. Unter **Einstellungen → Lizenztests** deine Google-Konten als Lizenztester eintragen — diese können den Kauf durchspielen, ohne dass Geld fließt.
2. App aus dem internen Test auf einem Gerät installieren (Opt-in-Link aus der Console).
3. 30 Übertragungen sind gratis; ab der 31. erscheint der Kauf-Dialog. Kauf mit Testkonto durchführen und prüfen, dass danach unbegrenzt übertragen werden kann — auch nach App-Neustart und Neuinstallation (der Kauf wird von Google Play wiederhergestellt).

## 6. Store-Eintrag

Unter **Store-Präsenz → Haupt-Store-Eintrag** mindestens:
- Kurzbeschreibung (80 Zeichen) und vollständige Beschreibung
- App-Symbol 512×512 px, Feature-Grafik 1024×500 px
- Mindestens 2 Screenshots (einfach Screenshots vom Handy)

## 7. Veröffentlichen

1. **Geschlossener Test** starten und die 12-Tester-Anforderung erfüllen (Familie/Freunde, 14 Tage).
2. Danach **Produktionszugriff beantragen** und ein Produktions-Release mit derselben AAB erstellen.
3. Erste Prüfung durch Google dauert typischerweise 1–7 Tage.

## Updates

Für jede neue Version: `versionCode` in `app/build.gradle.kts` erhöhen, CI bauen lassen, neue AAB in der Console hochladen.
