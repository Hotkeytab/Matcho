package com.example.Matcho.weather;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Locationforecast 2.0 « compact » de MET Norway (api.met.no) : gratuit, sans compte, données
 * CC BY 4.0. Le service exige un User-Agent identifiant l'application ; il ne contient aucune donnée
 * de membre. Délais bornés, pas de proxy ni de redirection.
 */
@Component
class MetNorway implements WeatherFetcher {
    private final ObjectMapper json;
    private final String agent;
    private final HttpClient client = HttpClient.newBuilder().proxy(ProxySelector.of(null))
            .followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(4)).build();

    MetNorway(ObjectMapper json, @Value("${matcho.weather.agent:MatchoServer/1.0 (mascotte meteo)}") String agent) {
        this.json = json;
        this.agent = agent;
    }

    @Override
    public Result fetch(double lat, double lon, String ifModifiedSince) {
        var uri = URI.create(String.format(Locale.ROOT,
                "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=%.1f&lon=%.1f", lat, lon));
        var builder = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(8)).header("User-Agent", agent).GET();
        if (ifModifiedSince != null) builder.header("If-Modified-Since", ifModifiedSince);
        try {
            var response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            Long expires = response.headers().firstValue("Expires").map(MetNorway::date).orElse(null);
            if (response.statusCode() == 304) return new Result(304, null, null, null, expires, ifModifiedSince);
            if (response.statusCode() != 200) return Result.failed(response.statusCode());
            var first = json.readTree(response.body()).path("properties").path("timeseries").path(0).path("data");
            var details = first.path("instant").path("details");
            var summary = first.has("next_1_hours") ? first.path("next_1_hours") : first.path("next_6_hours");
            String symbol = summary.path("summary").path("symbol_code").asText(null);
            Double temperature = details.has("air_temperature") ? details.get("air_temperature").asDouble() : null;
            Double wind = details.has("wind_speed") ? details.get("wind_speed").asDouble() : null;
            if (symbol == null && temperature == null) return Result.failed(502);
            return new Result(200, symbol, temperature, wind, expires,
                    response.headers().firstValue("Last-Modified").orElse(null));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.failed(-1);
        } catch (Exception e) {
            return Result.failed(-1);
        }
    }

    private static Long date(String header) {
        try {
            return ZonedDateTime.parse(header, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli();
        } catch (Exception e) {
            return null;
        }
    }
}
