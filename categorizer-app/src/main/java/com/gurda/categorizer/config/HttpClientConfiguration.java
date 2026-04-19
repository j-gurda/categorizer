package com.gurda.categorizer.config;

import com.gurda.categorizer.config.properties.HttpClientsProperties;
import com.gurda.categorizer.config.properties.HttpUseCaseProperties;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.io.HttpClientConnectionManager;
import org.apache.hc.core5.util.Timeout;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
class HttpClientConfiguration {

    @Bean
    RestClientRegistry restClientRegistry(HttpClientsProperties properties) {
        Map<String, RestClientRegistry.Entry> entries = new LinkedHashMap<>();

        properties.clients().forEach((useCaseName, props) -> {
            RestClient client = buildRestClient(props);
            entries.put(useCaseName, new RestClientRegistry.Entry(client, props));
        });

        return new RestClientRegistry(Map.copyOf(entries));
    }

    private RestClient buildRestClient(HttpUseCaseProperties props) {
        HttpClientConnectionManager connectionManager = PoolingHttpClientConnectionManagerBuilder.create()
                .setMaxConnTotal(props.maxTotal())
                .setMaxConnPerRoute(props.maxPerRoute())
                .setDefaultConnectionConfig(ConnectionConfig.custom()
                        .setConnectTimeout(Timeout.of(props.connectTimeout()))
                        .build())
                .build();

        CloseableHttpClient httpClient = HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(RequestConfig.custom()
                        .setResponseTimeout(Timeout.of(props.responseTimeout()))
                        .setConnectionRequestTimeout(Timeout.of(props.connectionRequestTimeout()))
                        .build())
                .build();

        return RestClient.builder()
                .requestFactory(new HttpComponentsClientHttpRequestFactory(httpClient))
                .baseUrl(props.baseUrl())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.apiKey())
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }
}
