package com.example.Matcho.weather;

/** Accès à MET Norway, remplaçable dans les tests. */
public interface WeatherFetcher {
    /** Réponse réduite : 200 avec prévision, 304 inchangée, autre code ou -1 en cas de panne réseau. */
    record Result(int code, String symbol, Double temperature, Double wind, Long expires, String lastModified) {
        static Result failed(int code) { return new Result(code, null, null, null, null, null); }
    }

    Result fetch(double lat, double lon, String ifModifiedSince);
}
