package com.beigene.beone.gateway.webclient;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.openssl.PEMKeyPair;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.net.URL;

@Service
public class DocuSignWebClient {
    private static final String CLIENT_ID = "93cd1db1-c031-4cbf-be23-896253bdefd7";
    private static final String USER_EMAIL = "ded8288d-1dcd-42c9-a113-4d63cff74c60";
    private static final String ACCOUNT_ID = "84ba0449-1bc3-40eb-a7ee-45be135dff35";
    private RSAPrivateKey privateKey;
    private WebClient docusignWebClient;

    @Autowired
    public DocuSignWebClient(WebClientFactory webClientFactory) throws Exception {
        // 使用工厂创建指向外部地址的WebClient
        this.docusignWebClient = webClientFactory.createExternalWebClient(
                "https://account-d.docusign.com"
        );

        URL resource = getClass().getClassLoader().getResource("private_key.pem");
        String path = resource.getPath();
        this.privateKey = readPrivateKeyFromFile(path);
    }

    // POST 请求转发方法
    public <T> Mono<T> forwardRequest(String targetUrl, String requestBody, Class<T> responseType, Map<String, String> headers) {
        return docusignWebClient.post()
                .uri(targetUrl) // 设置目标 URI
                .contentType(MediaType.APPLICATION_JSON) // 设置内容类型
                .headers(httpHeaders -> headers.forEach(httpHeaders::add)) // 添加请求头 // 根据需要设置合适的请求头
                .bodyValue(requestBody) // 发送请求体
                .retrieve()
                .onStatus(status -> !status.is2xxSuccessful(),
                        response -> response.bodyToMono(String.class)
                                .flatMap(error -> {
                                    return Mono.error(new RuntimeException("请求转发失败: " + error));
                                }))
                .bodyToMono(responseType); // 返回指定类型的 Mono
    }

    // GET 请求转发方法
    public <T> Mono<T> forwardGetRequest(String targetUrl, Class<T> responseType, Map<String, String> headers) {
        return docusignWebClient.get()
                .uri(targetUrl) // 设置目标 URI
                .headers(httpHeaders -> headers.forEach(httpHeaders::add)) // 添加请求头
                .retrieve()
                .onStatus(status -> !status.is2xxSuccessful(),
                        response -> response.bodyToMono(String.class)
                                .flatMap(error -> {
                                    return Mono.error(new RuntimeException("请求转发失败: " + error));
                                }))
                .bodyToMono(responseType); // 返回指定类型的 Mono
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

    private RSAPrivateKey readPrivateKeyFromFile(String filePath) throws Exception {
        StringBuilder pemStringBuilder = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new FileReader(filePath))) {
            String line;
            while ((line = br.readLine()) != null) {
                pemStringBuilder.append(line).append("\n");
            }
        } catch (IOException e) {
            throw new RuntimeException("读取私钥文件失败: " + e.getMessage(), e);
        }

        return parsePrivateKey(pemStringBuilder.toString());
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

