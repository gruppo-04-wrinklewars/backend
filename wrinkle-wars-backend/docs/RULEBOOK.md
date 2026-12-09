<div align="center">

# 🦷 WRINKLE WARS

### *Il gioco di carte collezionabili dove l'esperienza conta davvero.*

![Carte](https://img.shields.io/badge/carte-80-8B5E3C?style=for-the-badge)
![Anziani](https://img.shields.io/badge/anziani-65-C9A227?style=for-the-badge)
![Oggetti](https://img.shields.io/badge/oggetti-15-dc143c?style=for-the-badge)
![Fazioni](https://img.shields.io/badge/fazioni-4-4C6A92?style=for-the-badge)
![Modalità](https://img.shields.io/badge/modalit%C3%A0-Base%20%7C%20Acciacchi%20in%20arrivo-6B8E4E?style=for-the-badge)

**Regolamento ufficiale · Aggiornamento del 9 dicembre 2026**

*The Elders · Laboratorio Integrato · ITS ICT Piemonte*

</div>

---

## Indice

1. [Le carte](#1-le-carte)
2. [Il mazzo](#2-il-mazzo-base)
3. [La partita](#3-la-partita)
4. [Modalità Acciacchi](#4-modalità-acciacchi-variante)
5. [Crediti](#5-crediti)
6. [Pacchetti](#6-pacchetti)
7. [Sfide](#7-sfide)
8. [Scambi](#8-scambi)
9. [Integrità del portale](#9-integrità-del-portale)

---

## 1. Le carte

Il set iniziale del gioco comprende **80 modelli di carta**: **65 anziani** e **15 consumabili**. Il catalogo può crescere nel tempo; le quantità, le statistiche e le composizioni riportate nelle tabelle si riferiscono al set iniziale.

| Modalità | Contenuto | Stato |
|---|---|---|
| ⚔️ **Base (Rissa)** | Solo anziani | Attiva: 65 anziani nel set iniziale |
| 🔮 **Acciacchi** (variante) | Anziani e consumabili | In arrivo: 15 consumabili visibili solo nel catalogo |

> 🚨 Nella versione attuale è disponibile solo la modalità Base, chiamata **Rissa** nel portale. I consumabili non sono ottenibili né utilizzabili. Le carte ritirate dal catalogo attivo restano consultabili nella collezione e negli storici, ma non entrano in nuovi mazzi validi o nelle nuove estrazioni; gli snapshot già acquisiti non vengono riscritti.

Ogni anziano possiede due statistiche:

- **HP :** rappresentano la sua difesa e sono simboleggiati dalle pillole 💊.
- **ATK :** rappresenta la sua capacità offensiva ed è simboleggiato dalla dentiera 🦷.

> 🚨 Il **peso** di una carta è `ATK + HP`. Serve a limitare la forza complessiva del mazzo. Le statistiche della tabella delle rarità si riferiscono al set iniziale; le nuove carte devono rispettare gli intervalli configurati per la propria rarità. Il limite teorico di combattimento si basa su ATK almeno 1 e HP al massimo 11.

### Fazioni

Quattro fazioni, legate da un ciclo di vantaggi. Chi è **forte** contro una fazione ottiene **+1 ATK** quando la affronta.

```mermaid
flowchart LR
    S["🦉 Saggi"] -- "+1 ATK" --> B["😤 Brontoloni"]
    B -- "+1 ATK" --> N["📼 Nostalgici"]
    N -- "+1 ATK" --> M["💭 Smemorati"]
    M -- "+1 ATK" --> S
```

| Fazione | Batte | Subisce il bonus di |
|---|---|---|
| 🦉 **Saggi** | Brontoloni | Smemorati |
| 😤 **Brontoloni** | Nostalgici | Saggi |
| 📼 **Nostalgici** | Smemorati | Brontoloni |
| 💭 **Smemorati** | Saggi | Nostalgici |

> 🚨 Esiste **solo il bonus**, nessun malus: chi è battuto non perde nulla, subisce soltanto il bonus avversario. Tra fazioni non collegate non succede niente.

### Composizione set

| Fazione | ⚪ Porcellana | 🥈 Argento | 🥇 Oro | 💎 Diamante | **Totale** |
|---|:---:|:---:|:---:|:---:|:---:|
| 🦉 Saggi | 8 | 5 | 2 | 1 | **16** |
| 😤 Brontoloni | 8 | 5 | 2 | 1 | **16** |
| 📼 Nostalgici | 7 | 5 | 3 | 1 | **16** |
| 💭 Smemorati | 7 | 5 | 3 | 2 | **17** |
| **Totale** | **30** | **20** | **10** | **5** | **65** |

### Rarità

| Rarità | Carte | ATK | HP | Copie max per mazzo | Max per mazzo |
|---|:---:|:---:|:---:|:---:|:---:|
| ⚪ **Dentiera di porcellana** | 30 | 2–4 | 4–7 | 4 | libero |
| 🥈 **Dentiera d'argento** | 20 | 3–5 | 5–8 | 3 | 8 |
| 🥇 **Dentiera d'oro** | 10 | 4–6 | 6–9 | 2 | 4 |
| 💎 **Dentiera di diamante** | 5 | 5–7 | 8–11 | 1 | 2 |


---

## 2. Il mazzo (Base)

Un mazzo è composto da **15 a 20 anziani**. Il portale verifica lato server tutti i vincoli, compresa la proprietà e la disponibilità delle copie:

| # | Vincolo | Valore |
|:---:|---|---|
| 1 | Copie massime e massimi per rarità | come tabella paragrafo 1 |
| 2 | Carte della stessa fazione | **massimo metà del mazzo** |
| 3 | Peso totale del mazzo (ATK + HP) | **≤ 90 + 5 × numero di carte** |

| Carte nel mazzo | 15 | 16 | 17 | 18 | 19 | 20 |
|---|:---:|:---:|:---:|:---:|:---:|:---:|
| **Peso massimo** | 165 | 170 | 175 | 180 | 185 | 190 |
| **Max per fazione** | 7 | 8 | 8 | 9 | 9 | 10 |

> 🚨 Il tetto di peso impedisce di costruire il mazzo solo con le carte più forti e cresce con il numero di carte: un mazzo più piccolo può avere carte un po' più forti, ma non troppo. Il limite per fazione evita che vinca sempre una fazione sola.

- Ogni giocatore può **comporre e salvare fino a 10 mazzi**, incluso lo Starter del Tramonto. Il nome deve essere non vuoto e lungo al massimo 100 caratteri.
- Un modello di carta identifica una carta del catalogo; ogni copia posseduta è un'istanza distinta di quel modello.
- Una stessa copia può essere utilizzata in più mazzi salvati. All'interno di un singolo mazzo non è possibile inserire più copie di quante se ne possiedano, anche se la rarità consentirebbe un numero maggiore.
- Per ogni modello occorre conservare le copie necessarie ai mazzi salvati. Le copie in eccedenza possono essere scambiate se non sono già riservate o impegnate in battaglia. Ad esempio, con 3 copie possedute e un massimo di 2 richieste da un singolo mazzo, può essere scambiata al massimo una copia. Si considera la quantità massima richiesta da un singolo mazzo, non la somma delle quantità di tutti i mazzi.
- Una copia riservata per uno scambio aperto non può essere utilizzata per salvare un mazzo che richieda quella copia.
- Nelle sfide il **mazzo avversario completo resta nascosto** fino al termine della partita; durante la battaglia si vedono le carte rivelate dal combattimento.
- Durante una richiesta di sfida in attesa si possono modificare o eliminare i mazzi salvati: lo snapshot (la copia dei dati del mazzo associata alla sfida) rimane invariato.
- Durante una battaglia in corso, i partecipanti non possono modificare o eliminare i propri mazzi, né scambiare le copie ancora possedute e impegnate nella battaglia.

---

## 3. La partita

### Definizioni

| Termine | Significato |
|---|---|
| **Round** | Un colpo simultaneo tra le due creature in campo |
| **Turno** | Uno scontro completo: i round fino alla morte di almeno una creatura |
| **Punti Casa** | La vita del giocatore: ognuno ha una **casa di riposo da 20 Punti Casa** |

### Preparazione

1. Il server **mescola** i due mazzi con un seed casuale. Il seed viene salvato, quindi la partita è riproducibile e testabile.
2. Ogni giocatore **pesca la prima carta** del proprio mazzo.
3. Le due creature si sfidano.

### Round

- L'**ATK effettivo** è l'ATK della carta più il bonus di fazione, se spetta.
- Ogni creatura perde HP pari all'ATK effettivo avversario, **contemporaneamente**.
- Gli HP persi **non si rigenerano**. L'ATK base non cambia mai; l'ATK effettivo può cambiare in funzione della fazione della creatura avversaria.
- Se nessuna creatura arriva a 0 HP, si gioca un **nuovo round** tra le stesse carte.


> 🚨 Con ATK minimo 1 e HP massimi 11, uno scontro dura al massimo **11 round**: il loop infinito è impossibile. Si tratta di un limite teorico, non di un controllo aggiuntivo del motore: lo scontro termina quando muore almeno una creatura.

### Turno

| Situazione | Cosa succede |
|---|---|
| **Muore una creatura** | Il suo proprietario subisce un danno alla casa pari a **ATK effettivo del vincitore − HP che la sconfitta aveva prima dell'ultimo round**. Può valere 0. La vincitrice **resta in campo** con gli HP ridotti. |
| **Muoiono entrambe** | Nessun danno alle case. |
| **Dopo ogni morte** | Chi ha perso la creatura **pesca la successiva** (entrambi, se sono morte entrambe). |

> 📋 **Esempio.** A (ATK 5, HP 6) contro C (ATK 2, HP 7), nessun bonus di fazione.
>
> - **Round 1:** A scende a 4 HP, C a 2 HP.
> - **Round 2:** A scende a 2 HP, C muore.
> - **Danno alla casa di C** = 5 − 2 = **3**. A resta in campo con 2 HP.


### Esito

| Condizione | Esito |
|---|---|
| I Punti Casa di un giocatore arrivano a 0 | **Perde** quel giocatore |
| Un giocatore non ha più creature né in campo né nel mazzo da pescare (casa indifesa) | **Perde** quel giocatore, anche se ha più Punti Casa |
| Casa indifesa per entrambi nello stesso turno | Vince chi ha più Punti Casa. A parità: **pareggio** |
| Raggiunto il **limite di 40 turni** | Vince chi ha più Punti Casa. A parità: **pareggio** |

Dopo ogni turno si controllano nell'ordine i Punti Casa, l'esaurimento dei mazzi e il limite di turni. Gli HP delle creature e i Punti Casa mostrati non scendono sotto 0.

> 🚨 Il limite di 40 turni non si raggiunge mai per costruzione: ogni turno muore almeno una delle 40 creature, quindi se ne giocano al massimo 39.

### Cronologia

Per ogni turno il sistema registra le carte in campo, gli HP dopo ogni round, l'esito, il danno alla casa e i Punti Casa residui. Il risultato è consultabile da entrambi i giocatori, con vincitore o pareggio, numero di turni, motivo della conclusione, replay e log testuale della battaglia. I turni vengono mostrati progressivamente, circa ogni 0,5 secondi. Il server rende disponibili solo i turni già trascorsi e non comunica il risultato definitivo prima della conclusione registrata. Chiudere il popup o il browser non interrompe la battaglia, gestita lato server.

---

## 4. Modalità Acciacchi (variante)

> 🚨 **In arrivo — modalità non ancora disponibile.** La variante è una modalità separata. La modalità Base non cambia e resta sempre giocabile. Per adesso Acciacchi è mostrata soltanto come funzionalità futura: i 15 consumabili sono visibili nel catalogo ma non ottenibili né utilizzabili. Il pacchetto Cassetto è visibile come futuro, non acquistabile e non apribile.

Le regole e gli effetti seguenti descrivono il progetto della variante; durata, precedenze, interazioni e casistiche limite saranno definiti prima della sua implementazione.

Il mazzo ha **da 20 a 25 carte**: **da 15 a 20 anziani** (con tutti i vincoli del paragrafo 2; il peso conta solo gli anziani) e **5 consumabili**, con **massimo 2 copie** per consumabile.

### Come funzionano i consumabili

- Un consumabile pescato si applica automaticamente alla **prossima creatura** che entra in gioco per quel giocatore. Poi si pesca subito la carta successiva.
- Più consumabili consecutivi si **sommano** sulla stessa creatura.
- Gli effetti durano **finché la creatura è in campo**.
- Gli **Imprevisti** restano nascosti all'avversario finché non scattano, e si usano **una sola volta**.
- Uno scontro non può superare **30 round**: se li raggiunge, le due creature escono.

### 🍲 Rimedi della nonna

| # | Carta | Effetto |
|:---:|---|---|
| 1 | **Brodo di Gallina** | +3 HP al prossimo round |
| 2 | **Camomilla della Sera** | immunità danni nel primo round |
| 3 | **Sciroppo della Nonna** | se scende a 2 HP o meno, recupera 3 HP |
| 4 | **Elisir di Rosmarino** | +3 ATK al prossimo round |
| 5 | **Fumenti acqua e sale** | +2 HP e +2 ATK |

### ⚡ Imprevisti

| # | Carta | Effetto |
|:---:|---|---|
| 1 | **Pavimento Bagnato** | Nel primo round del prossimo scontro, l'ATK avversario è −2 (minimo 1) |
| 2 | **Colpo di Fortuna** | La prima volta che la tua creatura scenderebbe a 0 HP, resta a 1 |
| 3 | **Pennichella Pomeridiana** | La creatura avversaria non attacca nel primo round del prossimo scontro |
| 4 | **Dentiera Rubata** | Il prossimo danno che infliggi alla casa avversaria è +2 |
| 5 | **Eredità Inattesa** | Quando la tua casa scende a 8 Punti Casa o meno, recuperi 5 punti |

### 🕰️ Cimeli di famiglia

| # | Carta | Effetto |
|:---:|---|---|
| 1 | **Bastone del Nonno** | +2 ATK |
| 2 | **Cappotto di Lana** | −1 ai danni subiti per round (minimo 1) |
| 3 | **Dentiera di Scorta** | +3 HP |
| 4 | **Occhiali da Lettura** | Annulla il bonus di fazione avversario |
| 5 | **Orologio da Taschino** | +1 ATK per ogni round dopo il primo, contato per scontro |

---

## 5. Crediti

### Primo accesso

Alla registrazione il giocatore riceve:

> 🃏 **Starter del Tramonto con 15 carte anziano distinte**, selezionate tra quelle attive di peso minore e assegnate alla sua collezione.

> 🎁 **3 pacchetti Ricordi** gratuiti, ancora da aprire.

> 💰 **0 crediti iniziali.**

### Streak di accesso

Il **primo giorno** di accesso dà **0 crediti** e avvia la serie a 1. Ogni giorno **consecutivo** successivo dà **+3**. Dopo uno o più giorni saltati, il successivo accesso valido riavvia la serie a 1, senza accredito; il record personale resta conservato. Il giorno è calcolato dal server nel fuso Europe/Rome.

Conta la prima attività autenticata valida della giornata: registrazione, login, ripristino di una sessione Remember me, completamento dell'attivazione staff o richiesta che riconosce correttamente l'identità di un account idoneo. Una sessione già aperta può quindi contare il giorno successivo senza un nuovo login. Le visite pubbliche, le sessioni non valide e il semplice browser lasciato aperto senza attività autenticata non attribuiscono crediti. Nessun doppio accredito, neppure con più dispositivi o richieste contemporanee.

Il server conserva gli accessi osservati e fornisce nella dashboard il calendario della settimana da lunedì a domenica, la serie corrente, il record, il saldo, i crediti guadagnati oggi e gli slot premio utilizzati. Non vengono ricostruite retroattivamente le presenze anteriori all'introduzione del calendario.

| Giorno | 1 | 2 | 3 | 4 | 5 | 6 |
|---|:---:|:---:|:---:|:---:|:---:|:---:|
| Accesso | ✅ | ✅ | ✅ | ❌ | ✅ | ✅ |
| Crediti | 0 | +3 | +3 | 0 | 0 | +3 |

### Partite giocate

| Fonte | Crediti |
|---|:---:|
| 🏆 Vittoria | **15** |
| 🤝 Pareggio | **5** |
| 💀 Sconfitta | **0** |

### Regole anti-abuso

- Ogni giocatore ha **3 slot giornalieri per le partite valide ai fini dei premi**.
- Conta soltanto la **prima partita completata contro ciascun avversario** nella giornata, indipendentemente dall'esito. Questa partita consuma uno slot anche in caso di sconfitta (0 crediti), purché ci siano ancora slot disponibili.
- Le partite successive contro lo stesso avversario nella stessa giornata non attribuiscono crediti e non consumano altri slot. Si possono continuare a giocare liberamente.
- Esauriti i 3 slot, le ulteriori partite non attribuiscono crediti, anche contro nuovi avversari.
- Il giorno di riferimento è quello del completamento della battaglia, nel fuso Europe/Rome. Una partita iniziata prima di mezzanotte e conclusa dopo appartiene al nuovo giorno.
- Quando Acciacchi sarà disponibile, i limiti saranno **condivisi tra Base e Acciacchi**, non separati per modalità.

| Situazione | Crediti delle battaglie | Slot consumati |
|---|---|:---:|
| 3 sconfitte contro 3 avversari diversi, poi una vittoria | 0 | 3 |
| Sconfitta contro Mario, poi vittoria contro Mario | 0 | 1 |
| Pareggio contro Mario, poi vittoria contro Mario | 5 | 1 |
| 3 pareggi contro avversari diversi, poi una vittoria | 15 | 3 |
| 3 sconfitte contro lo stesso avversario, poi vittoria contro un nuovo avversario | 15 | 2 |

Gli esempi presuppongono che non siano già stati consumati slot nella giornata. I limiti valgono per il singolo giocatore.

### Quanto si guadagna

| | Crediti al giorno | Un pacchetto Ricordi ogni |
|---|:---:|:---:|
| **Giocatore medio** (3 partite, 50% di vittorie) | circa 25 | circa 4 giorni |
| **Massimo teorico** | 48 | circa 2 giorni |

> 🚨 Le stime presuppongono accessi consecutivi e 3 partite valide contro avversari distinti; la stima media assume 50% di vittorie e nessun pareggio. Il massimo teorico è 45 crediti il primo giorno e 48 nei giorni consecutivi successivi.

---

## 6. Pacchetti

I seguenti sono i pacchetti del catalogo iniziale; l'offerta, i prezzi e le composizioni dei pacchetti acquistabili sono quelli configurati dal portale al momento dell'operazione.

| Pacchetto | Contenuto | Prezzo | Disponibilità |
|---|---|:---:|---|
| 📦 **Ricordi** | 4 porcellana + 1 argento | **100** crediti | Attivo |
| 🏅 **Medaglie** | 2 porcellana + 2 argento + 1 oro | **400** crediti | Attivo |
| 💎 **Reliquie** | 2 argento + 2 oro + 1 diamante | **1.000** crediti | Attivo |
| 🗄️ **Cassetto** *(solo Acciacchi)* | 1 Rimedio + 1 Imprevisto + 1 Cimelio | **100** crediti | In arrivo: non acquistabile né apribile |

I pacchetti disponibili si acquistano esclusivamente con i crediti del gioco. Nella versione attuale non è possibile acquistare crediti con denaro reale né convertirli in denaro.

### Acquisto e apertura

- L'acquisto è consentito solo se il saldo è sufficiente; il costo viene sottratto dai crediti e il pacchetto viene aggiunto all'inventario come **non aperto**.
- L'apertura è un'operazione distinta dall'acquisto: il giocatore può conservare i pacchetti e aprirli successivamente.
- Ogni pacchetto può essere aperto **una sola volta**, anche in caso di richieste simultanee. Le carte estratte vengono aggiunte alla collezione del giocatore.
- I pacchetti gratuiti seguono le stesse regole di apertura, senza costo di acquisto. Lo staff autorizzato può regalare pacchetti Base attivi tramite le operazioni tracciate del backoffice.
- Un pacchetto Base ottenuto prima del suo ritiro rimane apribile; le estrazioni utilizzano i modelli attivi al momento dell'apertura.

### Casualità

- Ogni pacchetto Base contiene cinque carte; le quote per rarità sono quelle della composizione configurata. La casualità sta nella scelta del modello attivo *dentro* la rarità.
- **Nessun doppione** dello stesso modello nello stesso pacchetto. I doppioni tra pacchetti differenti sono consentiti.
- Il Cassetto, quando sarà disponibile, estrarrà un consumabile a caso per ogni categoria.
- Le probabilità teoriche dipendono dalla composizione del pacchetto e dal numero di modelli attivi per rarità. Le tabelle seguenti valgono per il set iniziale interamente attivo; possono variare se il catalogo cambia.

| Rarità | Probabilità di uno specifico modello in una singola estrazione della rarità |
|---|:---:|
| ⚪ Porcellana | 1 su 30 |
| 🥈 Argento | 1 su 20 |
| 🥇 Oro | 1 su 10 |
| 💎 Diamante | 1 su 5 |

### Probabilità per pacchetto

Per le composizioni iniziali, assumendo estrazioni uniformi senza ripetizione dello stesso modello all'interno del pacchetto, la probabilità di trovare una specifica carta è data dal numero di estrazioni della sua rarità diviso per il numero di modelli di quella rarità.

| Rarità della carta cercata | Ricordi | Medaglie | Reliquie |
|---|:---:|:---:|:---:|
| ⚪ Porcellana | 13,33% | 6,67% | 0% |
| 🥈 Argento | 5% | 10% | 10% |
| 🥇 Oro | 0% | 10% | 20% |
| 💎 Diamante | 0% | 0% | 20% |

### Collezione

Il completamento si misura sui modelli distinti posseduti, non sul numero complessivo di copie. Questi sono due riferimenti teorici per il set iniziale, non due contatori necessariamente distinti nell'interfaccia:

| Indicatore | Totale | Con tutti i 65 anziani posseduti |
|---|:---:|:---:|
| Collezione Base | 65 anziani | 65/65 — 100% |
| Catalogo completo | 80 modelli | 65/80 — 81,25% |

I 15 consumabili rimangono nel catalogo completo anche prima del rilascio di Acciacchi.

### Quanto costa collezionare

| Obiettivo | Costo medio |
|---|---|
| Completare le **65 carte** | circa **18.900 crediti** (90° percentile: 24.800) |
| Avere tutti e **5 i diamanti** | circa **11,5 pacchetti Reliquie** |
| Avere tutti e **15 i consumabili** | circa **15,6 Cassetti** |

Completare la collezione richiede circa **760 giorni** al ritmo medio e **395 giorni** al massimo teorico. Sono stime indicative, non tempi garantiti; la stima relativa ai Cassetti riguarda la futura modalità Acciacchi.

### Espansioni

> 📈 Dopo un tot di mensilità verranno **rilasciate nuove carte** che consentono di prolungare
  il gioco per evitare che i giocatori lo finiscano in breve tempo.

---

## 7. Sfide

### Invio e risposta

La sfida è una richiesta asincrona tra due giocatori idonei: attivi, non cancellati e con l'eventuale configurazione staff completata. Non è possibile sfidare se stessi. La modalità disponibile è Rissa.

1. Il giocatore A cerca il giocatore B, sceglie un proprio mazzo valido e invia la richiesta.
2. B può rifiutare oppure accettare la sfida scegliendo un proprio mazzo valido.
3. All'accettazione il server avvia la battaglia usando gli snapshot dei mazzi dei partecipanti.

### Abbinamento automatico

In alternativa alla ricerca per nickname, il giocatore può scegliere un proprio mazzo valido e chiedere un abbinamento automatico. Il server seleziona un account idoneo con risorse di gioco inizializzate, dando precedenza ai giocatori con sessione valida e attività negli ultimi due minuti; tra i candidati usa l'accesso più recente e, a parità, l'ID più basso. Se nessuno è online può scegliere un giocatore offline con un accesso precedente registrato. La selezione non è una garanzia che l'avversario accetti: viene inviata una normale richiesta in attesa, soggetta agli stessi vincoli e alla risposta del destinatario. Se non vi è un destinatario idoneo o i vincoli non sono soddisfatti, l'operazione viene rifiutata.

| Regola | Dettaglio |
|---|---|
| Richiesta in attesa | Massimo una sfida inviata in attesa per giocatore |
| Battaglia in corso | Massimo una battaglia attiva per giocatore |
| Rifiuto | Consentito al destinatario prima dell'avvio |
| Annullamento | Consentito al proponente prima dell'avvio |
| Scadenza | 72 ore dall'invio se la battaglia non è iniziata |
| Account disattivato | Non compare nella ricerca dei giocatori e non può ricevere nuove sfide |
| Mazzo avversario | Il mazzo completo rimane nascosto fino alla fine della partita |

### Snapshot dei mazzi

- Al momento dell'invio viene salvato lo snapshot del mazzo del proponente; al momento dell'accettazione viene salvato quello del destinatario. Gli snapshot conservano le carte e le statistiche necessarie alla simulazione.
- Una stessa copia può essere coinvolta negli snapshot di più richieste in attesa.
- Modificare, rinominare o eliminare un mazzo salvato mentre una richiesta è in attesa non altera lo snapshot. La sfida si svolge comunque e viene registrata normalmente anche se il mazzo originale non esiste più.
- Lo snapshot di una richiesta in attesa non impedisce di scambiare le carte che non sono più necessarie a nessun mazzo salvato e non sono altrimenti riservate. La proprietà attuale di una copia non modifica retroattivamente lo snapshot.
- Durante la battaglia in corso, invece, i partecipanti non possono modificare o eliminare i propri mazzi né scambiare le copie ancora possedute coinvolte nella battaglia. Le altre copie restano soggette alle normali regole degli scambi.

### Svolgimento e storico

- La battaglia viene simulata lato server; i turni sono mostrati circa ogni 0,5 secondi. La durata dipende dal numero di turni e dalla conclusione effettivamente registrata.
- Chiudere il browser o il popup non interrompe la battaglia.
- Il risultato e lo storico sono persistenti. Il server registra i dati delle battaglie in corso nel database e completa le partite scadute tramite un processo periodico, con assegnazione dei premi una sola volta. Questo non costituisce una garanzia di continuità in caso di perdita del database o di interruzioni infrastrutturali.
- Entrambi i giocatori possono consultare il replay, il risultato e il motivo della conclusione nello storico, anche se il mazzo usato è stato successivamente modificato o eliminato.
- Una battaglia già iniziata termina normalmente anche se uno dei partecipanti cancella il proprio account (vedi paragrafo 9).

---

## 8. Scambi

Lo scambio è **1 carta contro 1 carta** tra giocatori attivi. Non è possibile scambiare crediti, proporre più carte nello stesso scambio o scambiare con se stessi.

### Fasi dello scambio diretto

1. **Proposta completa:** A seleziona B, una propria copia scambiabile da offrire e il modello di carta che desidera ricevere da B. Il server verifica i requisiti e riserva soltanto la copia di A; la carta richiesta a B non è ancora riservata.
2. **Decisione del destinatario:** B vede entrambe le carte della proposta e può accettare o rifiutare. Non è prevista una controproposta, né una seconda conferma da parte di A.
3. **Accettazione:** il server ricontrolla i partecipanti e le disponibilità, sceglie una copia effettivamente scambiabile del modello richiesto a B e trasferisce entrambe le carte nella stessa transazione.

| Regola | Dettaglio |
|---|---|
| Scambio in uscita | Massimo una proposta inviata ancora in attesa per giocatore |
| Accettazione | Solo il destinatario può accettare la proposta completa |
| Controproposta | Non prevista nella versione attuale; si può chiudere la proposta e crearne una nuova |
| Rifiuto | Consentito al destinatario prima del trasferimento |
| Annullamento | Consentito al proponente prima del trasferimento |
| Scadenza | 72 ore dall'invio iniziale |
| Account disattivato | Non può ricevere nuove proposte; l'accettazione è bloccata se un partecipante non è più idoneo |
| Fine senza trasferimento | Rifiuto, annullamento o scadenza liberano la copia offerta |

### Proprietà e disponibilità

- La collezione scambiabile di un altro giocatore mostra soltanto i modelli e le quantità disponibili: non i suoi mazzi, i dati privati o gli identificatori delle singole copie.
- Si trasferiscono copie fisiche possedute; per la carta richiesta si indica il modello, non una specifica copia altrui. La disponibilità mostrata è indicativa e può cambiare prima dell'accettazione.
- Si devono conservare le quantità necessarie ai mazzi salvati e rispettare le riserve di scambio e battaglia dei paragrafi 2 e 7. Le sfide in attesa da sole non bloccano copie.
- Se all'accettazione una delle carte non è più scambiabile, l'operazione viene rifiutata senza trasferimenti parziali. La proposta può restare in attesa, con la copia offerta ancora riservata, fino a rifiuto, annullamento o scadenza.
- Lo storico registra i due passaggi di proprietà. Una copia può essere scambiata **un numero illimitato di volte in scambi successivi**, purché sia ogni volta disponibile e appartenga al proponente. È vietato il trasferimento concorrente incompatibile della stessa copia.
- Le vecchie proposte con controproposta eventualmente presenti in un database storico non sono nuove proposte dirette: non possono essere accettate aggirando il consenso. La loro gestione segue le procedure di chiusura o riconciliazione autorizzate.

---

## 9. Integrità del portale

### Registrazione e account

- Email e nickname devono essere univoci. La registrazione richiede email, nickname e password valida; nome e cognome sono facoltativi. Email fino a 254 caratteri, nome e cognome fino a 80 ciascuno, password di almeno 8 caratteri e al massimo 72 byte UTF-8. L'informativa privacy resta consultabile e le preferenze cookie restano gestibili; la registrazione non richiede più i precedenti campi di accettazione o versione dell'informativa.
- I crediti non sono trasferibili direttamente tra utenti e il saldo non può diventare negativo.
- Le sessioni ordinarie scadono dopo 30 minuti di inattività. Con **Ricordami**, un giocatore può ripristinare la sessione con un dispositivo ricordato per 30 giorni secondo i controlli del server; l'uscita revoca il dispositivo corrente. Gli account staff non ricevono il dispositivo Remember me.
- Il recupero password usa un link personale monouso valido 15 minuti; il reset revoca le precedenti sessioni. In un ambiente dimostrativo locale la posta viene catturata in Mailpit, non consegnata all'indirizzo reale. Le identità staff a credenziali dimostrative fisse non possono cambiare email o password né utilizzare il recupero password.
- Un account disattivato non può operare e non è reperibile nella ricerca di giocatori per nuove sfide e scambi. Eventuali richieste già aperte non possono essere accettate o completate mentre l'account è disattivato; rimangono soggette alle normali regole di chiusura e scadenza.
- La cancellazione definitiva elimina fisicamente l’account e tutti i suoi dati personali e privati dal database applicativo, senza conservare un profilo sostitutivo. Annulla le richieste di sfida e gli scambi ancora pendenti, liberando le copie riservate. Una battaglia già in corso, invece, termina normalmente e il suo risultato resta consultabile dall'altro partecipante.
- Negli storici l'account disattivato conserva le informazioni visibili in precedenza. Se l'account è cancellato, il nome del giocatore viene sostituito da **Account eliminato**, mantenendo soltanto i dati condivisi della battaglia o dello scambio per gli altri partecipanti, senza alcun collegamento all’account eliminato.

| Regola | Dettaglio |
|---|---|
| 🔒 **Carte in scambio** | Una copia non può stare in due scambi aperti contemporaneamente |
| 🧊 **Carte in battaglia** | Una copia coinvolta in una battaglia in corso non può essere scambiata dal proprietario partecipante; una semplice richiesta in attesa non blocca la copia |
| ⏳ **Scadenze** | Le richieste di sfida e di scambio ancora aperte scadono dopo 72 ore dall'invio |
| 🚨 **Eliminazione** | Le richieste pendenti sono annullate; le battaglie già iniziate terminano normalmente |
| 🔄 **Concorrenza** | Nessuna duplicazione di carte o accrediti per operazioni simultanee; la stessa copia può essere scambiata nuovamente dopo la conclusione di uno scambio |

### Staff e backoffice

Gli account staff attivi, con configurazione completata e risorse di gioco inizializzate, possono partecipare alle attività di gioco e ricevere i normali premi, nel rispetto dei medesimi vincoli. Le eccezioni amministrative sono disciplinate di seguito.

La gerarchia dei ruoli amministrativi è **OWNER > ADMIN > DEVELOPER**.

- Lo staff non può modificare le password degli altri utenti; ciascun account gestisce la propria password attraverso le procedure personali previste.
- OWNER e ADMIN possono modificare ruolo, stato o eliminare account di livello strettamente inferiore, nei limiti previsti; non possono utilizzare queste operazioni su se stessi. DEVELOPER non può cambiare ruoli, disattivare o cancellare account tramite il backoffice. Non si può assegnare un ruolo pari o superiore al proprio.
- OWNER, ADMIN e DEVELOPER possono rettificare crediti e regalare un pacchetto Base attivo a destinatari autorizzati di livello inferiore, anche a se stessi. Ogni operazione richiede una motivazione ed è registrata nell'audit; il saldo non può diventare negativo.
- L'archivio generico è in sola lettura, con filtri, ordinamento, paginazione ed esportazione CSV controllati. Le modifiche sono possibili soltanto mediante le operazioni dedicate autorizzate: gestione account, catalogo, pacchetti, pubblicazioni, assistenza e manutenzione secondo il ruolo.
- Le carte e i pacchetti possono essere creati o ritirati secondo i vincoli del catalogo; immagini e descrizioni sono gestibili con operazioni dedicate. Le immagini del catalogo sono salvate dal server, non dipendono da un collegamento esterno. Le formule del combattimento, i vantaggi di fazione e i limiti delle ricompense non sono modificabili tramite l'archivio.
- Gli snapshot e i risultati storici non sono riscritti dalle modifiche amministrative. Le operazioni amministrative sono tracciate nell'audit.

### Manutenzione programmata

OWNER e ADMIN possono programmare o annullare una finestra di manutenzione. Durante una finestra attiva non si possono creare, modificare, rinominare o eliminare mazzi, acquistare o aprire pacchetti, inviare o accettare sfide e scambi. Restano consentiti consultazione, validazione non persistente dei mazzi e rifiuto o annullamento di richieste da parte dei partecipanti autorizzati. Le battaglie già avviate proseguono secondo le regole ordinarie. La programmazione futura non blocca le operazioni prima dell'inizio della finestra.

### Notifiche personali

Il portale dispone di una casella di notifiche lato server per sfide, conclusioni di battaglia, scambi, annunci e programmazione della manutenzione. Gli avvisi sono privati, consultabili anche dopo il logout o la riattivazione dell'account e possono essere marcati come letti o non letti. La lettura non equivale ad accettare una proposta. Le notifiche non sono cancellabili singolarmente dal giocatore; vengono rimosse con la cancellazione definitiva del destinatario. Il server conserva la cronologia e non genera retroattivamente gli avvisi di vecchie sfide o scambi.

---

<div align="center">

*🦷 Wrinkle Wars · The Elders · ITS ICT Piemonte*

</div>
