# Wrinkle Wars V8.2.0 — Manutenzione e backoffice

Base: V8.1.1 con cancellazione fisica degli account. Il motore, il rulebook, il catalogo CSV, le entità JPA e le regole di gioco non sono stati modificati. Nessuna nuova funzionalità per i giocatori, nessuna nuova migrazione SQL/Flyway, nessun nuovo recupero battaglie, rate limiting o recupero password. La logica di cancellazione V8.1.1 e il suo upgrade preesistente sono conservati. Nessun reset richiesto dalla V8.2.0; eseguire comunque un backup prima dell'avvio su dati esistenti.

## Interventi

- Test di concorrenza PostgreSQL: acquisto con saldo sufficiente per un solo pacchetto, doppia apertura della stessa bustina, accredito giornaliero da due login concorrenti. Tre nuovi test reali su transazioni indipendenti, oltre ai test già presenti.
- Cancellazione account: esteso il test JUnit preesistente con controlli su ticket, risposte, audit diretto/indiretto e riferimenti storici. Nessuna modifica al servizio di cancellazione.
- API: errori ProblemDetail per dati non validi, conflitti di integrità e di locking, CSRF e alcuni ID non trovati. I payload di successo preesistenti restano compatibili. Non tutti gli errori possibili sono stati provati con richieste HTTP reali.
- CRUD: campi economici, timestamp operativi e tipo carta protetti; modifica email/nickname attraverso AccountService; tabelle di consensi, ticket, risposte e statistiche delle carte protette da modifica generica. Il catalogo testuale resta modificabile, ma la creazione/eliminazione di modelli e la modifica di statistiche anziani sono riservate a procedure dedicate, non al CRUD generico. I ticket si gestiscono dall'apposita sezione. Conservata la gerarchia OWNER/ADMIN/DEVELOPER.
- Sessioni: rotazione ID dopo login, onboarding e cambio password; controllo della corrispondenza password/ruolo a ogni accesso autenticato; timeout inattività 30 minuti; revoca quando l'account è assente, disattivato o le credenziali/il ruolo non corrispondono più. Sessioni già aperte prima dell'aggiornamento richiedono un nuovo login. In caso di disattivazione e successiva riattivazione senza una richiesta nel mezzo, non è garantita la revoca della vecchia sessione. Nessuna persistenza delle sessioni dopo riavvio.
- Cookie: HttpOnly, SameSite=Lax e tracciamento solo cookie; flag Secure disponibile nel profilo HTTPS. Non imposto su HTTP locale, che deve restare utilizzabile. Non è incluso un certificato o un proxy TLS. La configurazione Docker è esclusivamente locale, non per Internet.
- Swagger/OpenAPI: mantenuta la dipendenza esistente, descritti login/sessione/CSRF, nuove API amministrative documentabili da Swagger.
- Paginazione amministrativa: utenti, storico, collezioni e altre tabelle via `/api/backoffice/data/{table}?page=0&size=30`; ticket e audit via nuovi endpoint con `items`, `page`, `size`, `total`, `totalPages`. Dimensione 1–100. I payload legacy delle liste giocatore non vengono modificati, né tutte le query del gioco sono state ripaginate.
- Dashboard amministrativa: conteggi di account, copie possedute, acquisti, sfide, scambi, ticket e audit; nessuna nuova statistica giocatore.
- Audit: filtri combinabili per operatore, operazione, tabella, record e intervallo temporale; esportazione CSV degli stessi filtri con escaping e protezione da formule foglio elettronico; limite esplicito 10.000 righe, restringere i filtri per esportazioni più grandi. Ordinamento stabile data/ID.
- Pulizia mirata: separato servizio di query amministrative, rimossi alcuni import inutilizzati e la dipendenza Flyway test non utilizzata; nessuna riscrittura generale del progetto.
- Docker: due Dockerfile, Compose, Nginx e profilo Spring `docker`, servizi esposti soltanto su localhost. Le credenziali fisse del DB sono interne a Compose; nessun nuovo file `.env` o variabile da impostare da parte dell'utente. La configurazione esterna già presente nel progetto è preservata.

## Avvio con Docker Desktop

Aprire Docker Desktop e un terminale nella cartella `wrinkle-wars-backend`.

```powershell
docker compose up --build -d
docker compose ps
docker compose logs -f backend
```

- Gioco: http://localhost:5173
- Swagger: http://localhost:8080/swagger-ui.html
- API: http://localhost:8080/api

`docker compose down` ferma i servizi conservando il volume. Non eseguire `docker compose down -v` se si vogliono conservare i dati. Il database Compose non importa automaticamente quello PostgreSQL esistente sul computer: parte da un proprio volume. Non usare contemporaneamente servizi locali sulle porte 5173 e 8080.

## Verifica locale (Windows)

Avviare un database PostgreSQL come indicato nel README originale per lo sviluppo senza Docker.

```powershell
.\mvnw.cmd clean test
cd frontend
npm ci
npm run build
```

Per i test di integrazione, usare un database PostgreSQL **separato e sacrificabile**, ad esempio `wrinklewars_erasure_test`. Si riutilizza il flag di test già presente nella versione 8.1.1, senza introdurre nuove variabili applicative:

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/wrinklewars_erasure_test"
$env:DB_USERNAME="postgres"
$env:DB_PASSWORD="postgres"
$env:WW_ERASURE_DB_TEST="true"
.\mvnw.cmd "-Dtest=AccountErasurePostgresTest,ShopConcurrencyPostgresTest" test
Remove-Item Env:WW_ERASURE_DB_TEST
Remove-Item Env:DB_URL
Remove-Item Env:DB_USERNAME
Remove-Item Env:DB_PASSWORD
```

Adeguare le credenziali al database di test già creato. Non usare il database di gioco. Verificare anche in browser dashboard, CRUD, accesso ai percorsi staff, filtri e CSV, logout, password, sessioni, acquisti e scambi. I test reali di concorrenza degli scambi e delle battaglie non sono stati aggiunti in questa revisione; restano da eseguire/verificare quelli esistenti e le prove multiutente.

## Esito verifiche nell'ambiente di consegna

- Java 21, parsing sintattico con il compilatore (senza dipendenze): 138 sorgenti, 0 errori sintattici.
- Parsing TypeScript dei file JS/JSX: 30 sorgenti, 0 errori sintattici.
- POM XML, Compose YAML e package-lock JSON: parsing riuscito.
- Maven: wrapper non ha potuto scaricare la distribuzione; build e test JUnit NON eseguiti.
- npm: cache incompleta; installazione online non completata; build Vite NON eseguita.
- Docker/PostgreSQL: non disponibili nell'ambiente; immagini, avvio, integrazione e persistenza non verificati.

Il parsing non equivale a compilazione, type checking, test o avvio del progetto. Versione candidata da verificare in locale, non release certificata.
