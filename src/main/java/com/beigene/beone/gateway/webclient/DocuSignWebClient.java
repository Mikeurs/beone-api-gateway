package com.beigene.beone.gateway.webclient;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.openssl.PEMKeyPair;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;
import java.util.Date;

@Service
public class DocuSignWebClient {
    private static final String CLIENT_ID = "93cd1db1-c031-4cbf-be23-896253bdefd7";
    private static final String USER_EMAIL = "ded8288d-1dcd-42c9-a113-4d63cff74c60";
    private static final String PRIVATE_KEY = """
            -----BEGIN RSA PRIVATE KEY-----
            MIIEogIBAAKCAQEAjhTsz9YTb3521USgUV731OjBUAScKUwIxO6gX4s3tmxsDa6g
            wzZovgu3f5ISDmH0VQSVIqROMzht5xNjXSbMtdwRcKrp0vEljHQo3H8gW5wGeXWs
            I9F80KkikgWLetIQ3VW3+qrWl3yLHtZ/3MjmFKBhyNFwzU3cJWZLwtIZ2D0CjzzV
            6qNrljqgJIafMSQUbiiEi9gtFFhGJQRlVjX2HCYD7KTTrG9wJ7ZbL8Da8cnr76QI
            wz5yt6KI2ZvQ8/Vgab3gxItngu7yLoZuVMJag7ediZqEYfMiMIy8KDhOeeYJFcRU
            GkuSR2JnL5zK29zmitx228nr2mOHtxtAJ9IPVQIDAQABAoIBABr+s0q+yhUMMmBN
            aGdlc5F+gqIlKhV3lo/yJcLZdOWiXnpQBEfqycZX/A6PLoKQjmdr1jkNfjUhotH9
            X0rm0Qy5ig+9zWzQd/miZVQVjEyTjbBckO8CQaR0ijazun9Es8MV4v2LoXeJSHZ8
            uzDz87EWEtYgov3C7hGmCL10hUgN8JZCewGPgJoZ3bEe/me17HU7Tsv3tpeeqTSF
            3QuZJWuKyb6vM3xQfhGWCselFDSzhLNKYOaAYr46iT+Nq51Oij0rgK16uRvOV1X+
            k3jdXRrWlfnFV+0vxFdmRkxK5UCQc4v7n3KsxVEpCHpNkAlarCgigvCFFyEyip6J
            pdP08KECgYEA05l8CqFzQSyvnd4xdtSq/Cy06Fy52qoSKQfeCoq+nKLGnVuvvaMt
            BBITRPOWqgGaExHf5PS2KecHE13kIi3pQAGns7Mqlm5FGRh80/OEHKd71U+//qy1
            p/Hdh03ksclBTydrDERGtuRLcq2tBm1NqC3nNG2tSwwxlbZcqyH44OECgYEAq+Ul
            F7RFeiziHjXErR0rTMA0ci5Gem/2r62BhhQC2CmCvH1QYv6ix/u1nRR7poGdMwHw
            UWjusiNbqzk9kSNFRojk9xhEgoM1AEfevMrUP50sjn483Sq3rTfnDpnMDZJutEyU
            PwvAYlsEn6RTkNRgHw9wzzb/KIruf7zM8hKF2PUCgYBYkQqpTHB4XCLZmhHsIhG7
            YV8LTxx/mOXnBKL8mJw15a/qV2EUqAMEjChCmQ579BWwW6/yHjdNDKUahxcg80SJ
            BOhTv+9YbalAWs6MzIWElNmxLCM5jsKuG/9UTdcmTw2l+uLEjKNok9+8jVM5uHBj
            r2rxt+Jr4huzBVR+UMbiIQKBgGiVmIXdltAI8uKykCFLuAaQgthds1/XM14b0MyE
            7F4ck4CfNgOlLeFDEnKp/bmG7uAT8+V0VJZp0OJSh1UBAqsxqy1zxGsr7VloYOq4
            9X5m4K8pu1pNHUf01U4a4P349AYa+a+KNNkiy6Nd1cIulPUQ7fAFZCWEsith8cfu
            4STpAoGAEvuDpif0p+vDW5SO4hXGWLZ0HCnz3nNcE/WHTSMvt/lsQLiW1DVhtXkk
            kYSi7uLcqRINpxWTpj6gu1lj6hhbmRqflr3ncayVm0Vk6tJOg9vlWxIO6F0RqXm3
            kcFWjmDAsqaHEmpgMGbF9Rm7ACVmWGhg70vJHUDqRkF8fyNg6N4=
            -----END RSA PRIVATE KEY-----
            """;


    private final WebClient docusignWebClient;

    @Autowired
    public DocuSignWebClient(WebClientFactory webClientFactory) {
        // 使用工厂创建指向外部地址的WebClient
        this.docusignWebClient = webClientFactory.createExternalWebClient(
                "https://account-d.docusign.com"
        );
    }

    public Mono<String> getOAuthToken() {
        try {
            // 生成 JWT
            String jwtToken = generateJwtToken();

            // 发送请求以交换访问令牌
            return docusignWebClient.post()
                    .uri("/oauth/token")
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .bodyValue("grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer&assertion=" + jwtToken)
                    .retrieve()
                    .onStatus(status -> !status.is2xxSuccessful(),
                            response -> response.bodyToMono(String.class)
                                    .flatMap(error -> {
                                        //log.error("Error getting Access Token: {}", error);
                                        return Mono.error(new RuntimeException("OAuth 失败: " + error));
                                    }))
                    .bodyToMono(String.class);
                    //.doOnSuccess(response -> logger.info("Access Token 成功: {}", response))
                    //.doOnError(e -> logger.error("Access Token 失败: {}", e.getMessage()));
        } catch (Exception e) {
            //logger.error("Error in generating JWT", e);
            return Mono.error(e);
        }
    }

    public Mono<String> getJwtToken() {
        try {
            // 创建 JWT
            String jwtToken = generateJwtToken();

            // 发送请求以交换访问令牌
            return docusignWebClient.post()
                    .uri("/oauth/token")
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .bodyValue("grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer&assertion=" + jwtToken)
                    .retrieve()
                    .bodyToMono(String.class)
                    .doOnError(e -> System.err.println("Error getting Access Token: " + e.getMessage()))
                    .doOnSuccess(response -> System.out.println("Access Token: " + response));
        } catch (Exception e) {
            return Mono.error(new RuntimeException("Error in generating JWT", e));
        }
    }

    private String generateJwtToken() throws Exception {
        // 转换 PEM 格式私钥
        RSAPrivateKey privateKey = parsePrivateKey(PRIVATE_KEY);

        // 使用 jjwt 生成 JWT Token
        return Jwts.builder()
                .setIssuer(CLIENT_ID)
                .setSubject(USER_EMAIL)
                .setAudience("account-d.docusign.com")
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + 3600 * 1000)) // 1 小时有效期
                .claim("scope", "signature impersonation")
                .signWith(SignatureAlgorithm.RS256,privateKey)
                .compact();
    }

    private RSAPrivateKey parsePrivateKey(String pemKey) throws Exception {
        PEMParser pemParser = new PEMParser(new StringReader(pemKey));
        Object object = pemParser.readObject();
        pemParser.close();

        // 如果是 PEMKeyPair，提取私钥
        if (object instanceof org.bouncycastle.openssl.PEMKeyPair pemKeyPair) {
            JcaPEMKeyConverter converter = new JcaPEMKeyConverter();
            return (RSAPrivateKey) converter.getKeyPair(pemKeyPair).getPrivate();
        } else if (object instanceof RSAPrivateKey rsaPrivateKey) {
            return rsaPrivateKey; // 如果直接是 RSAPrivateKey 对象
        }

        throw new IllegalArgumentException("提供的 PEM 格式私钥不受支持或无效");
    }

}

