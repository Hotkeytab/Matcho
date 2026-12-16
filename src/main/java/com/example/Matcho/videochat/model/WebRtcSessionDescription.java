package com.example.Matcho.videochat.model;

/** Description SDP du format historique qui associe le type de négociation au contenu de session. */
public class WebRtcSessionDescription {

    private String type;
    private String sdp;

    /** Constructeur sans argument utilisé pour la désérialisation. */
    public WebRtcSessionDescription() {
    }

    /**
     * Associe le type de négociation au texte SDP.
     * @param type type du message ou de la description
     * @param sdp texte de négociation
     */
    public WebRtcSessionDescription(String type, String sdp) {
        this.type = type;
        this.sdp = sdp;
    }

    /** @return type du message de signalisation historique */
    public String getType() {
        return type;
    }

    /** @param type type du message de signalisation historique */
    public void setType(String type) {
        this.type = type;
    }

    /** @return description de session WebRTC */
    public String getSdp() {
        return sdp;
    }

    /** @param sdp description de session WebRTC */
    public void setSdp(String sdp) {
        this.sdp = sdp;
    }
}
