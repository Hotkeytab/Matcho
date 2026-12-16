package com.example.Matcho.videochat.model;

/**
 * Ancien format de signalisation vidéo. Le canal privé actuel déduit les interlocuteurs de la rencontre
 * active.
 */
public class VideoChatMessage {

    private String type;
    private String roomId;
    private String sender;
    private String receiver;
    private WebRtcSessionDescription sdp;
    private WebRtcCandidate candidate;

    /** Constructeur sans argument utilisé pour la désérialisation. */
    public VideoChatMessage() {
    }

    /**
     * Construit une enveloppe de signalisation historique.
     * @param type type du message ou de la description
     * @param roomId salon indiqué par le client historique
     * @param sender émetteur déclaré
     * @param receiver destinataire déclaré
     */
    public VideoChatMessage(String type, String roomId, String sender, String receiver) {
        this.type = type;
        this.roomId = roomId;
        this.sender = sender;
        this.receiver = receiver;
    }

    /** @return type du message de signalisation historique */
    public String getType() {
        return type;
    }

    /** @param type type du message de signalisation historique */
    public void setType(String type) {
        this.type = type;
    }

    /** @return référence du salon du protocole historique */
    public String getRoomId() {
        return roomId;
    }

    /** @param roomId référence du salon du protocole historique */
    public void setRoomId(String roomId) {
        this.roomId = roomId;
    }

    /** @return émetteur déclaré sur le transport historique */
    public String getSender() {
        return sender;
    }

    /** @param sender émetteur déclaré sur le transport historique */
    public void setSender(String sender) {
        this.sender = sender;
    }

    /** @return destinataire déclaré par l’ancien client */
    public String getReceiver() {
        return receiver;
    }

    /** @param receiver destinataire déclaré par l’ancien client */
    public void setReceiver(String receiver) {
        this.receiver = receiver;
    }

    /** @return description de session WebRTC */
    public WebRtcSessionDescription getSdp() {
        return sdp;
    }

    /** @param sdp description de session WebRTC */
    public void setSdp(WebRtcSessionDescription sdp) {
        this.sdp = sdp;
    }

    /** @return candidat de connectivité ICE */
    public WebRtcCandidate getCandidate() {
        return candidate;
    }

    /** @param candidate candidat de connectivité ICE */
    public void setCandidate(WebRtcCandidate candidate) {
        this.candidate = candidate;
    }
}