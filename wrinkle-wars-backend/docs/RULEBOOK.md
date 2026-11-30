<div align="center">

# 🦷 WRINKLE WARS

### *Il gioco di carte collezionabili dove l'esperienza conta davvero.*

![Carte](https://img.shields.io/badge/carte-80-8B5E3C?style=for-the-badge)
![Anziani](https://img.shields.io/badge/anziani-65-C9A227?style=for-the-badge)
![Oggetti](https://img.shields.io/badge/oggetti-15-dc143c?style=for-the-badge)
![Fazioni](https://img.shields.io/badge/fazioni-4-4C6A92?style=for-the-badge)
![Modalità](https://img.shields.io/badge/modalit%C3%A0-Base%20%7C%20Acciacchi%20in%20arrivo-6B8E4E?style=for-the-badge)

**Regolamento ufficiale · Versione 1.0**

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

Il catalogo del gioco ha **80 carte**: **65 anziani** e **15 consumabili**.

| Modalità | Contenuto | Stato |
|---|---|---|
| ⚔️ **Base** | Solo anziani | Attiva: 65 anziani disponibili |
| 🔮 **Acciacchi** (variante) | Anziani e consumabili | In arrivo: 15 consumabili visibili solo nel catalogo |

> 🚨 Nella versione attuale è disponibile solo la modalità Base. I consumabili non sono ottenibili né utilizzabili.

Ogni anziano possiede due statistiche:

- **HP :** rappresentano la sua difesa e sono simboleggiati dalle pillole 💊.
- **ATK :** rappresenta la sua capacità offensiva ed è simboleggiato dalla dentiera 🦷.

> 🚨 Il **peso** di una carta è `ATK + HP`. Serve a limitare la forza complessiva del mazzo. Le statistiche della tabella delle rarità si riferiscono al set attuale; per le future carte della Base valgono ATK minimo 1 e HP massimi 11.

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

- Ogni giocatore può **comporre e salvare fino a 10 mazzi**.
- Un modello di carta identifica una carta del catalogo; ogni copia posseduta è un'istanza distinta di quel modello.
- Una stessa copia può essere utilizzata in più mazzi salvati. All'interno di un singolo mazzo non è possibile inserire più copie di quante se ne possiedano, anche se la rarità consentirebbe un numero maggiore.
- Le copie già utilizzate nei mazzi salvati non possono essere scambiate. Le copie in eccedenza sono scambiabili: ad esempio, se un giocatore possiede 3 copie di un modello e ne utilizza 2 nei propri mazzi, può scambiare la copia eccedente. Per le copie condivise tra mazzi si considera la quantità massima necessaria in un singolo mazzo, non la somma delle quantità di tutti i mazzi.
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

Per ogni turno il sistema registra le carte in campo, gli HP dopo ogni round, l'esito, il danno alla casa e i Punti Casa residui. Il risultato è consultabile da entrambi i giocatori, con vincitore o pareggio, numero di turni, motivo della conclusione e replay della battaglia. I turni vengono mostrati progressivamente, circa ogni 0,5 secondi; chiudere il popup o il browser non interrompe la battaglia, gestita lato server.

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

> 🃏 **Mazzo Start con 15 carte anziano distinte**, selezionate tra quelle di peso minore e assegnate alla sua collezione.

> 🎁 **3 pacchetti Ricordi** gratuiti, ancora da aprire.

> 💰 **0 crediti iniziali.**

### Streak di accesso

Il **primo giorno** di accesso dà **0 crediti**. Ogni giorno **consecutivo** successivo dà **+3**. Un giorno saltato **azzera** la serie. Un solo accredito al giorno, con giorno calcolato dal server (Europe/Rome).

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
- I pacchetti gratuiti seguono le stesse regole di apertura, senza costo di acquisto.

### Casualità

- Il **numero di carte per rarità è fisso** in ogni pacchetto. La casualità sta nella scelta della carta *dentro* la rarità.
- **Nessun doppione** dello stesso modello nello stesso pacchetto. I doppioni tra pacchetti differenti sono consentiti.
- Il Cassetto, quando sarà disponibile, estrarrà un consumabile a caso per ogni categoria.
- Le probabilità sono **visibili all'utente**.

| Rarità | Probabilità di uno specifico modello in una singola estrazione della rarità |
|---|:---:|
| ⚪ Porcellana | 1 su 30 |
| 🥈 Argento | 1 su 20 |
| 🥇 Oro | 1 su 10 |
| 💎 Diamante | 1 su 5 |

### Probabilità per pacchetto

Assumendo estrazioni uniformi senza ripetizione dello stesso modello all'interno del pacchetto, la probabilità di trovare una specifica carta è data dal numero di estrazioni della sua rarità diviso per il numero di modelli di quella rarità.

| Rarità della carta cercata | Ricordi | Medaglie | Reliquie |
|---|:---:|:---:|:---:|
| ⚪ Porcellana | 13,33% | 6,67% | 0% |
| 🥈 Argento | 5% | 10% | 10% |
| 🥇 Oro | 0% | 10% | 20% |
| 💎 Diamante | 0% | 0% | 20% |

### Collezione

Il completamento si misura sui modelli distinti posseduti, non sul numero complessivo di copie. I progressi sono separati:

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

La sfida è una richiesta asincrona tra due giocatori attivi. Non è possibile sfidare se stessi.

1. Il giocatore A cerca il giocatore B, sceglie un proprio mazzo valido e invia la richiesta.
2. B può rifiutare oppure accettare la sfida scegliendo un proprio mazzo valido.
3. All'accettazione il server avvia la battaglia usando gli snapshot dei mazzi dei partecipanti.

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

- La battaglia viene simulata lato server; i turni sono mostrati circa ogni 0,5 secondi. La durata della visualizzazione dipende dal numero di turni ed è mediamente inferiore a 15 secondi.
- Chiudere il browser o il popup non interrompe la battaglia.
- Il risultato e lo storico sono persistenti: in caso di riavvio del server è previsto il recupero della battaglia, senza duplicazione dei premi.
- Entrambi i giocatori possono consultare il replay, il risultato e il motivo della conclusione nello storico, anche se il mazzo usato è stato successivamente modificato o eliminato.
- Una battaglia già iniziata termina normalmente anche se uno dei partecipanti cancella il proprio account (vedi paragrafo 9).

---

## 8. Scambi

Lo scambio è **1 carta contro 1 carta** tra giocatori attivi. Non è possibile scambiare crediti, proporre più carte nello stesso scambio o scambiare con se stessi.

### Fasi dello scambio

1. **Proposta:** il giocatore A sceglie il giocatore B e offre una propria copia scambiabile. La copia viene riservata, senza cambiare proprietario.
2. **Controproposta:** B sceglie una propria copia scambiabile, che viene a sua volta riservata. Non avviene ancora alcun trasferimento.
3. **Conferma:** A accetta oppure rifiuta la controproposta. Solo con la conferma finale entrambe le carte cambiano proprietario in un'unica operazione.

| Regola | Dettaglio |
|---|---|
| Scambio in uscita | Massimo una richiesta inviata ancora aperta per giocatore |
| Accettazione immediata | Non possibile: la controproposta è obbligatoria |
| Modifica della controproposta | Non prevista; si può annullare lo scambio |
| Conferma finale | Riservata al proponente iniziale |
| Rifiuto | B può rifiutare la proposta iniziale; A può rifiutare la controproposta |
| Annullamento | A può annullare lo scambio finché è aperto; B può ritirare la propria controproposta prima della conferma, annullando l'intero scambio |
| Scadenza | 72 ore dall'invio iniziale; la controproposta non rinnova la scadenza |
| Account disattivato | Non compare nella ricerca dei giocatori e non può ricevere nuovi scambi |
| Fine senza trasferimento | Rifiuto, annullamento o scadenza liberano le copie riservate |

### Proprietà e disponibilità

- Si scambiano singole copie possedute, non i modelli di catalogo. Una copia riservata per uno scambio non può essere contemporaneamente riservata in un altro scambio.
- Le copie impegnate in mazzi salvati o in battaglie in corso non sono scambiabili, secondo i vincoli dei paragrafi 2 e 7. Le richieste di sfida in attesa non costituiscono da sole un blocco allo scambio.
- Alla conferma il server ricontrolla proprietà e disponibilità. Il trasferimento è atomico: cambiano proprietario entrambe le copie oppure nessuna.
- Lo storico registra i passaggi di proprietà. Una stessa copia può essere scambiata **un numero illimitato di volte in scambi successivi**, purché ogni volta sia disponibile e appartenga al giocatore che la offre. È vietato soltanto il trasferimento concorrente incompatibile della stessa copia.

---

## 9. Integrità del portale

### Registrazione e account

- Email e nickname devono essere univoci. La registrazione richiede una password valida e l'accettazione dell'informativa privacy vigente.
- I crediti non sono trasferibili direttamente tra utenti e il saldo non può diventare negativo.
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

Gli account staff possono utilizzare tutte le funzionalità del gioco come gli altri giocatori, compresi streak, premi delle battaglie, sfide, scambi e pacchetti, nel rispetto degli stessi limiti.

La gerarchia dei ruoli amministrativi è **OWNER > ADMIN > DEVELOPER**.

- Lo staff non può modificare le password degli altri utenti; ciascun account gestisce la propria password attraverso le procedure personali previste.
- OWNER può modificare i dati di tutti i livelli; ADMIN non può modificare i dati di OWNER; DEVELOPER non può modificare i dati di OWNER o ADMIN. Non è consentito aggirare la gerarchia assegnando privilegi superiori ai propri.
- Il backoffice consente operazioni CRUD (creazione, lettura, aggiornamento ed eliminazione) sui dati amministrabili, nel rispetto dei permessi e dei vincoli di integrità. Non consente di modificare le regole del gioco, come vantaggi di fazione, formule di combattimento, vincoli dei mazzi e criteri delle ricompense.
- Le operazioni CRUD non possono alterare retroattivamente gli snapshot o i risultati storici. Le modifiche amministrative sono tracciate nell'audit.

---

<div align="center">

*🦷 Wrinkle Wars · The Elders · ITS ICT Piemonte*

</div>
