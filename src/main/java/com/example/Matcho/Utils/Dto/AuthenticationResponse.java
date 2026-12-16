package com.example.Matcho.Utils.Dto;

/**
 * Ancien format de réponse. Les routes de connexion et de renouvellement utilisent désormais
 * Sessions.Tokens.
 */
public class AuthenticationResponse {

    private final String jwt;
     private String UserName ;
      private String Rolename; 

    /**
     * Conserve le JWT, le pseudonyme et le rôle. Le paramètre UserID historique n’est pas stocké.
     *
     * @param jwt jeton signé de la réponse historique
     * @param UserID ancien paramètre conservé pour compatibilité et ignoré
     * @param userName pseudonyme du titulaire
     * @param rolename nom du rôle du compte
     */
    public AuthenticationResponse(String jwt, Long UserID, String userName, String rolename) {
		super();
		this.jwt = jwt;
		UserName = userName;
		Rolename = rolename;
	}

    /** @return pseudonyme renvoyé lors de la connexion */
	public String getUserName() {
		return UserName;
	}

    /** @param userName pseudonyme renvoyé lors de la connexion */
	public void setUserName(String userName) {
		UserName = userName;
	}

    /** @return nom du rôle attribué par le serveur */
	public String getRolename() {
		return Rolename;
	}

    /** @param rolename nom du rôle attribué par le serveur */
	public void setRolename(String rolename) {
		Rolename = rolename;
	}

    /** @return jeton signé de la réponse historique */
	public String getJwt() {
        return jwt;
    }
}