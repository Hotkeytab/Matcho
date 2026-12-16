package com.example.Matcho.videochat.model;

/** Candidat ICE du format historique avec identifiant de section média et index de ligne SDP. */
public class WebRtcCandidate {

    private String sdpMid;
    private int sdpMLineIndex;
    private String candidate;

    /** Constructeur sans argument utilisé pour la désérialisation. */
    public WebRtcCandidate() {
    }

    /**
     * Décrit une possibilité de connexion pour une section média.
     * @param sdpMid identifiant de section média
     * @param sdpMLineIndex index de la ligne média
     * @param candidate candidat ICE sérialisé
     */
    public WebRtcCandidate(String sdpMid, int sdpMLineIndex, String candidate) {
        this.sdpMid = sdpMid;
        this.sdpMLineIndex = sdpMLineIndex;
        this.candidate = candidate;
    }

    /** @return identifiant de la section média SDP */
    public String getSdpMid() {
        return sdpMid;
    }

    /** @param sdpMid identifiant de la section média SDP */
    public void setSdpMid(String sdpMid) {
        this.sdpMid = sdpMid;
    }

    /** @return index de la ligne média dans la description SDP */
    public int getSdpMLineIndex() {
        return sdpMLineIndex;
    }

    /** @param sdpMLineIndex index de la ligne média dans la description SDP */
    public void setSdpMLineIndex(int sdpMLineIndex) {
        this.sdpMLineIndex = sdpMLineIndex;
    }

    /** @return candidat de connectivité ICE */
    public String getCandidate() {
        return candidate;
    }

    /** @param candidate candidat de connectivité ICE */
    public void setCandidate(String candidate) {
        this.candidate = candidate;
    }
}