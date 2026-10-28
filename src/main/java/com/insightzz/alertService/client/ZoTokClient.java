package com.insightzz.alertService.client;

import com.insightzz.alertService.config.ZoTokProperties;
import com.insightzz.alertService.dto.LoginRequest;
import com.insightzz.alertService.dto.LoginResponse;
import com.insightzz.alertService.dto.ZoTokMessageRequest;
import com.insightzz.alertService.entity.ZoTokTokenEntity;
import com.insightzz.alertService.repository.ZoTokTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
public class ZoTokClient {

    private final RestClient restClient;

    private final ZoTokProperties properties;

    private final ZoTokTokenRepository tokenRepository;

    public String getValidToken() {

        Optional<ZoTokTokenEntity> token =
                getTokenFromDB();

        if (token.isPresent()) {

            if (System.currentTimeMillis()
                    < token.get().getExpiryTime()) {

                return token.get().getAccessToken();

            }

        }

        return login();

    }

    private String login() {

        LoginRequest request = LoginRequest.builder()
                .workspaceId(properties.getWorkspaceId())
                .clientId(properties.getClientId())
                .signature(properties.getSignature())
                .build();

        LoginResponse response =
                restClient.post()
                        .uri(properties.getLoginUrl())
                        .body(request)
                        .retrieve()
                        .body(LoginResponse.class);
        log.info("Login Response : {}", response);
        if (response == null || response.getToken() == null) {

            throw new RuntimeException("Unable to fetch ZoTok token");

        }

        Instant expiry =
                Instant.parse(response.getExpiresAt());

        long expiryTime =
                expiry.toEpochMilli() - 60000;

        saveToken(
                response.getToken(),
                expiryTime
        );

        return response.getToken();

    }

    private void saveToken(
            String token,
            Long expiryTime
    ) {

        tokenRepository.deleteAll();

        ZoTokTokenEntity entity =
                ZoTokTokenEntity.builder()
                        .accessToken(token)
                        .expiryTime(expiryTime)
                        .build();

        tokenRepository.save(entity);

    }

    private Optional<ZoTokTokenEntity> getTokenFromDB() {

        return tokenRepository
                .findTopByOrderByIdDesc();

    }

    public void sendMessage(
            ZoTokMessageRequest request
    ) {

        String token = getValidToken();
        //log.info("Authorization = Bearer {}", token);
        log.info("Payload = {}", request);
        try {

            restClient.post()

                    .uri(properties.getMessageUrl())

                    .header(
                            HttpHeaders.AUTHORIZATION,
                            "Bearer " + token
                    )

                    .contentType(MediaType.APPLICATION_JSON)

                    .body(request)

                    .retrieve()

                    .toBodilessEntity();

        }

        catch (HttpClientErrorException.Unauthorized ex){

            log.info("ZoTok token expired. Refreshing...");

            tokenRepository.deleteAll();

            token = login();


            restClient.post()

                    .uri(properties.getMessageUrl())

                    .header(
                            HttpHeaders.AUTHORIZATION,
                            "Bearer " + token
                    )

                    .contentType(MediaType.APPLICATION_JSON)

                    .body(request)

                    .retrieve()

                    .toBodilessEntity();

        }

    }

}
