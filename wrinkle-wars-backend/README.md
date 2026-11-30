# Wrinkle Wars - Backend

Backend Java 21 / Spring Boot 4.1.2 / PostgreSQL 17. La guida completa di installazione e distribuzione si trova nella [repository di integrazione](https://github.com/gruppo-04-wrinklewars/wrinkle-wars#readme). Il frontend React e pubblicato nella [repository frontend](https://github.com/gruppo-04-wrinklewars/frontend).

## Avvio locale del solo backend

1. Avviare Docker Desktop (container Linux).
2. Dalla directory `wrinkle-wars-backend`, creare il file locale `STAFF-CREDENTIALS.txt` copiando `STAFF-CREDENTIALS.example.txt` e compilando i valori con password temporanee uniche. Se si possiede la distribuzione originale autorizzata, si puo usare il suo file locale esclusivamente per il collaudo isolato. Non pubblicare il file o il test locale che contiene password.
3. Eseguire `docker compose up --build -d`.
4. Verificare `docker compose ps` e `docker compose logs --tail=100 backend`.
5. Swagger: http://localhost:8080/swagger-ui.html; OpenAPI: http://localhost:8080/v3/api-docs.

Il Compose di questa repository avvia solo backend e PostgreSQL. Monta il file staff in sola lettura; non incorpora password nell'immagine. `docker compose down` conserva i dati; `down -v` li elimina. Non usare il Compose locale in produzione.

## Collaudo JUnit

Usare Java 21/Maven oppure l'immagine Maven 3.9 con Java 21. Predisporre il file staff locale, un database PostgreSQL 17 NUOVO e sacrificabile e impostare le variabili WW_ERASURE_DB_TEST=true e WW_BE32_DB_TEST=true per eseguire anche cancellazione account, concorrenza e i test aggiunti durante l'integrazione. Sovrascrivere URL, utente, password e dialect del profilo test tramite proprieta JVM. Non usare il database del gioco. Il test originale StaffBootstrapCredentialsTest contiene password dimostrative e si esegue solo localmente dalla distribuzione autorizzata. Consultare i report target/surefire-reports e verificare che non vi siano test saltati, errori o fallimenti.

## Documentazione

- [Architettura](docs/ARCHITECTURE.md)
- [Regolamento](docs/RULEBOOK.md)
- [Changelog V8.2.0](docs/CHANGELOG-V8.2.0.md)
- [Configurazione locale](docs/CONFIGURAZIONE-LOCALE.md)
- [Reset database](docs/DATABASE_RESET.md) - operazione distruttiva, solo su esplicita scelta e dopo backup.

I documenti storici originali descrivono anche la precedente struttura monorepo con frontend interno. Per i percorsi attuali seguire questa guida e il README della repository di integrazione. Nessuna modifica alle regole di gioco o nuova migrazione dello schema.
