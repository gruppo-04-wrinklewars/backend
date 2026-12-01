# Backend V8.3.3 — BE-60–71

## Funzioni e contratti

- Dashboard staff `GET /api/backoffice/dashboard?days=7` (7, 14, 30): presenza autenticata deduplicata negli ultimi due minuti, metriche aggregate e giornaliere nel fuso Europe/Rome. Gli account staff iniziali sono inclusi nelle iscrizioni. I pacchetti pagati hanno `creditsSpent > 0`; quelli gratuiti non sono distinguibili dai regali nello schema storico.
- Filtri parametrizzati prima di paginazione/conteggio in `GET /api/backoffice/data/{table}`. Utenti: ID, nickname, ruolo, stato; carte: ID/nome, rarità/fazione ove applicabili, stato; transazioni: ID e ID utente. Visibilità degli archivi esistente preservata.
- Export `GET /api/backoffice/export/{table}`: users, elder_cards, consumable_cards, cards, credit_transactions, statistics; filtri, massimo 10.000 righe, UTF-8 BOM, escaping/formule, colonne consentite e audit. Export account/transazioni limitato al proprio account e ai gradi inferiori; niente email, password, hash o sessioni.
- Manutenzione: `GET /api/public/maintenance`, `PUT/DELETE /api/backoffice/maintenance`; gestione Owner/Admin, finestra persistente `[inizio, fine)`, risposta 503 sulle nuove mutazioni di gioco previste. Letture, login, assistenza, backoffice, annullamenti/rifiuti e partite già avviate restano possibili. Le richieste già ammesse possono terminare. Nuova tabella maintenance_window; date Instant UTC.
- Annunci: publish_at ed expire_at nullable in static_pages, validazione e filtro temporale pubblico; FAQ e annunci storici compatibili. Editor locale converte le date in ISO UTC.
- V8.3.1: fix della concorrenza degli autocrediti e autoregali, lock prima della lettura del proprio account. V8.3.2: readiness gate nel test di carico (80 carte, 3 pacchetti Base, 228 FAQ), log diagnostico prima della pulizia. V8.3.3 è una rifinitura frontend, non una nuova modifica applicativa backend.

## Collaudi della distribuzione locale (1 dicembre 2026)

- V8.3.0: 120/121 JUnit, errore concorrente individuato; V8.3.1: 121/121, nessun errore/fallimento/salto, Java 21 e PostgreSQL 17.12. Dei 121, 115 sono versionati e 6 riservati esclusivamente in locale.
- Upgrade V8.2.6 → V8.3.1 su database temporaneo con dati iniziali e annuncio legacy; snapshot dei dati rappresentativi conservato. Non è un upgrade di produzione o una verifica esaustiva di tutte le migrazioni possibili. Effettuare un backup prima di aggiornare un database reale.
- V8.3.2: 323/323 richieste, zero errori su 2/5/10 client locali; a 10 client 145,33 richieste/s, p95 265 ms. Non misura la capacità massima in produzione.
- V8.3.1: 12/12 test frontend e build Vite; V8.3.3: 17/17 test Node e verifica grafica simulata; collaudo manuale positivo riferito dall'autore. Frontend non incluso in questo commit backend.

## Riproduzione nel repository backend

Da wrinkle-wars-backend, PowerShell con Docker Desktop attivo e i due file staff riservati già presenti soltanto in locale:

```powershell
powershell -ExecutionPolicy Bypass -File .\test-v8.3.3-backend.ps1 -PreviousBackend "$HOME\Downloads\wrinkle-wars-v8.2.6-notifiche-shop\wrinkle-wars-backend"
powershell -ExecutionPolicy Bypass -File .\test-load-v8.3.0.ps1
```

Il runner backend non richiede una cartella frontend. L'upgrade usa un database sacrificabile separato. Non pubblicare il file STAFF-CREDENTIALS.txt, StaffBootstrapCredentialsTest.java, gli ZIP privati o i report locali. Il workflow .github/workflows/backend-tests.yml usa solo fixture sintetiche e verifica il totale di 115 test pubblicabili. L'esecuzione CI effettiva dovrà essere verificata nella PR. Il collaudo non certifica l'assenza di vulnerabilità e non copre ogni possibile race degli scambi.

Issue: #91–102. Il risultato del checkout e della CI sarà registrato nella PR; non chiudere anticipatamente le issue.
