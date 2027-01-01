# TaskShelf

App Android personale per tutte le cose da fare: attività, spesa, luoghi da visitare.
I dati restano sul telefono; escono solo se accendi il backup su Google Drive o il calendario su Google Calendar.

## Installare e aggiornare con Obtainium

1. In Obtainium tocca **Aggiungi app** e incolla `https://github.com/clubaudiolibro/TaskShelf`.
2. Tocca **Aggiungi**, poi **Installa**.
3. Le versioni nuove compaiono in Obtainium e si installano sopra la vecchia: i dati restano.
   **Non disinstallare** l'app per aggiornarla, altrimenti i dati si cancellano.

## Sottolivelli

In una lista, **Opzioni > Modifica lista > Sottolivelli**: nessuno, 1 o 2. Abbassando il numero le sottoattività più profonde restano salvate ma nascoste.

## Widget sulla Home

Tieni premuto un punto vuoto della Home, tocca **Widget**, cerca **TaskShelf** e scegli cosa mostrare: oggi, una vista o una lista.
Per cambiare lista: tocca il suo nome nella barra in alto. L'ingranaggio apre le impostazioni del widget, con lo sfondo più o meno trasparente.

## Google Drive e Google Calendar (una volta sola)

Google deve sapere che quest'app ha il permesso di usare il tuo account. Si usa lo **stesso progetto Google Cloud di MyBorsello e FilmShelf**.

1. Apri [console.cloud.google.com](https://console.cloud.google.com/) e in alto scegli quel progetto.
2. Menu ☰ → **API e servizi** → **Libreria**: **Google Drive API** deve risultare abilitata; cerca **Google Calendar API** e tocca **Abilita**.
3. Menu ☰ → **Google Auth Platform** → **Client** → **Crea client**.
4. Compila così:
   - Tipo di applicazione: **Android**
   - Nome: `TaskShelf`
   - Nome del pacchetto: `it.clubaudiolibro.taskshelf`
   - Impronta del certificato SHA-1: `34:E3:F0:A0:02:37:BD:DB:D9:85:C4:B4:D9:23:E2:26:2A:09:DE:F0`
5. Tocca **Crea**. Non c'è niente da scaricare né da copiare nell'app.
6. Se in **Google Auth Platform → Pubblico** il progetto è in "Test", controlla che il tuo indirizzo Gmail sia tra gli **utenti di prova**.
7. Nell'app: **Liste** → ingranaggio → accendi **Calendario TaskShelf** e **Copia settimanale**.

Il file su Drive **non è cifrato**, come in MyBorsello. Il calendario va in una sola direzione: quello che cambi in
Google Calendar non torna nell'app. L'app vede solo il calendario che ha creato lei.

## La chiave di firma

L'APK è firmato con una chiave salvata solo nei secret della repository (`SIGNING_KEYSTORE` e `SIGNING_PASSWORD`).
Deve restare **sempre la stessa**, altrimenti gli aggiornamenti non si installano sopra. GitHub non permette di
rileggere i secret: conserva la tua copia del file `TaskShelf-chiave-di-firma.txt`.

## Pubblicare una versione nuova

Si cambia `versione.txt`: nella prima riga il numero nuovo (`X.Y.Z`), sotto le novità. Quando la modifica arriva su
`main`, la Action **Release** compila l'APK firmato e crea tag e Release. Ogni pull request che cambia l'app deve aggiornarlo.

## Come è fatta

- `core/`: attività, ripetizioni, viste, regole del calendario, backup. Non dipende da Android.
- `app/`: schermate (Jetpack Compose), database (Room), promemoria, widget (Glance), Google Drive e Google Calendar.
- `prova-widget/`: finta Home che posa il widget sull'emulatore, solo per le prove.
- `data/Store.kt`: tutte le modifiche ai dati passano da qui; `data/Effects.kt` aggiorna promemoria, widget e calendario.
- Colori, caratteri e forme (grafica "Giornata"): `ui/theme/Theme.kt`.
- Ogni modifica al database richiede una migrazione (gli schemi stanno in `app/schemas/`).
- I test disegnano le schermate in `app/build/schermate`. Negli esempi ci sono solo dati inventati.

## Licenze

Carattere [Red Hat Display](docs/LICENSE-RedHatDisplay-OFL.txt), SIL Open Font License.
`DriveBackup.kt` e `GoogleAccess.kt` derivano da FilmShelf (GPL-3.0-or-later).
