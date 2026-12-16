package com.example.Matcho.messages;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Le test ne crée aucune connexion réseau. */
class LocalTranslatorTest {
    @Test void disabledMeansNoNetwork() throws Exception {
        var client=mock(HttpClient.class);
        assertNull(new LocalTranslator(new ObjectMapper(),false,client).translate("sample","fr"));
        verifyNoInteractions(client);
    }

    @SuppressWarnings("unchecked")
    @Test void wrongServiceNeverReceivesText() throws Exception {
        var client=mock(HttpClient.class);
        HttpResponse<String> denied=mock(HttpResponse.class);
        when(denied.statusCode()).thenReturn(403);
        doReturn(denied).when(client).send(any(),any());
        assertNull(new LocalTranslator(new ObjectMapper(),true,client).translate("sample","fr"));
        var request=ArgumentCaptor.forClass(HttpRequest.class);
        verify(client).send(request.capture(),any());
        assertEquals("GET",request.getValue().method());
        assertEquals(URI.create("http://127.0.0.1:5000/languages"),request.getValue().uri());
        assertTrue(request.getValue().bodyPublisher().isEmpty());
    }

    @SuppressWarnings("unchecked")
    @Test void onlyLoopbackTranslationRouteReceivesPost() throws Exception {
        var client=mock(HttpClient.class);
        HttpResponse<String> languages=mock(HttpResponse.class), result=mock(HttpResponse.class);
        when(languages.statusCode()).thenReturn(200);
        when(languages.body()).thenReturn("[{\"code\":\"fr\",\"targets\":[\"en\"]}]");
        when(result.statusCode()).thenReturn(200);
        when(result.body()).thenReturn("{\"translatedText\":\"bonjour\"}");
        doReturn(languages,result).when(client).send(any(),any());
        assertEquals("bonjour",new LocalTranslator(new ObjectMapper(),true,client).translate("hello","fr"));
        var request=ArgumentCaptor.forClass(HttpRequest.class);
        verify(client,times(2)).send(request.capture(),any());
        assertEquals("POST",request.getValue().method());
        assertEquals(URI.create("http://127.0.0.1:5000/translate"),request.getValue().uri());
    }
}
