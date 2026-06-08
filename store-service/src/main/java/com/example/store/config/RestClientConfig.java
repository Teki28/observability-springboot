package com.example.store.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {

    /*
     * Spring Boot auto-configures RestClient.Builder as a prototype bean, pre-wired with
     * Micrometer observation interceptors that propagate W3C TraceContext headers on
     * outbound requests — so traces automatically span across service boundaries.
     */

    @Bean
    public RestClient bankRestClient(
            RestClient.Builder builder,
            @Value("${services.bank.url}") String bankUrl) {
        return builder.baseUrl(bankUrl).build();
    }

    @Bean
    public RestClient stockRestClient(
            RestClient.Builder builder,
            @Value("${services.stock.url}") String stockUrl) {
        return builder.baseUrl(stockUrl).build();
    }
}
