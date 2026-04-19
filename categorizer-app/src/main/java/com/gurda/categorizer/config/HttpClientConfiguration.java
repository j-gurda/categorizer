package com.gurda.categorizer.config;

import com.gurda.categorizer.config.properties.HttpClientsProperties;
import com.gurda.categorizer.config.properties.HttpUseCaseProperties;
import com.gurda.categorizer.config.properties.OpenRouterProperties;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.io.HttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import static com.gurda.categorizer.config.HttpClientUseCase.OPEN_ROUTER;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.HttpHeaders.CONTENT_TYPE;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@Configuration(proxyBeanMethods = false)
class HttpClientConfiguration {

    @Bean
    @Qualifier("openRouter")
    PoolingHttpClientConnectionManager openRouterConnectionManager(HttpClientsProperties httpClientsProperties) {
        HttpUseCaseProperties props = httpClientsProperties.clients().get(OPEN_ROUTER);
        return PoolingHttpClientConnectionManagerBuilder.create()
                .setMaxConnTotal(props.maxTotal())
                .setMaxConnPerRoute(props.maxPerRoute())
                .setDefaultConnectionConfig(ConnectionConfig.custom()
                        .setConnectTimeout(Timeout.of(props.connectTimeout()))
                        .build())
                .build();
    }

    @Bean
    @Qualifier("openRouter")
    RestClient openRouterRestClient(
            @Qualifier("openRouter") PoolingHttpClientConnectionManager connectionManager,
            HttpClientsProperties httpClientsProperties,
            OpenRouterProperties openRouterProperties) {

        HttpUseCaseProperties props = httpClientsProperties.clients().get(OPEN_ROUTER);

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
                .defaultHeader(AUTHORIZATION, "Bearer " + openRouterProperties.apiKey())
                .defaultHeader(CONTENT_TYPE, APPLICATION_JSON_VALUE)
                .build();
    }
}
