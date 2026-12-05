package com.wrinklewars.entities;

/** Stable notification event types and default Italian player-facing text. */
public enum NotificationType {
    CHALLENGE_RECEIVED("Nuova sfida", "Hai ricevuto una nuova sfida."),
    CHALLENGE_ACCEPTED("Sfida accettata", "La tua sfida è stata accettata."),
    CHALLENGE_DECLINED("Sfida rifiutata", "La tua sfida è stata rifiutata."),
    CHALLENGE_CANCELLED("Sfida annullata", "Una sfida è stata annullata."),
    CHALLENGE_EXPIRED("Sfida scaduta", "Una sfida è scaduta."),
    BATTLE_COMPLETED("Battaglia conclusa", "La battaglia è terminata: consulta il risultato."),
    TRADE_RECEIVED("Nuovo scambio", "Hai ricevuto una proposta di scambio."),
    TRADE_COUNTER_OFFERED("Controproposta ricevuta", "Hai ricevuto una carta in controproposta."),
    TRADE_ACCEPTED("Scambio completato", "Lo scambio è stato completato."),
    TRADE_DECLINED("Scambio rifiutato", "La proposta di scambio è stata rifiutata."),
    TRADE_CANCELLED("Scambio annullato", "Una proposta di scambio è stata annullata."),
    TRADE_EXPIRED("Scambio scaduto", "Una proposta di scambio è scaduta."),
    ANNOUNCEMENT_PUBLISHED("Novità del Circolo", "È disponibile un nuovo annuncio."),
    MAINTENANCE_SCHEDULED("Manutenzione programmata", "È stata programmata una manutenzione.");

    private final String title;
    private final String message;
    NotificationType(String title, String message) { this.title = title; this.message = message; }
    public String title() { return title; }
    public String message() { return message; }
}
