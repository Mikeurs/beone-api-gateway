package com.beigene.beone.gateway.webclient;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import lombok.extern.slf4j.Slf4j;
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.openssl.PEMKeyPair;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.io.*;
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

@Slf4j
@Service
public class DocuSignWebClient {
    private static final String CLIENT_ID = "93cd1db1-c031-4cbf-be23-896253bdefd7";
    private static final String USER_EMAIL = "ded8288d-1dcd-42c9-a113-4d63cff74c60";
    private RSAPrivateKey privateKey;
    private WebClient docusignWebClient;

    @Autowired
    public DocuSignWebClient(WebClientFactory webClientFactory) throws Exception {
        // 使用工厂创建指向外部地址的WebClient
        this.docusignWebClient = webClientFactory.createExternalWebClient(
                "https://account-d.docusign.com"
        );

        this.privateKey = readPrivateKeyFromFile("private_key.pem");
    }

    // POST 请求转发方法
    public <T> Mono<T> forwardRequest(String targetUrl, String requestBody, HttpHeaders headers, String token, Flux<DataBuffer> bodyFlux) {
        return docusignWebClient.post()
                .uri(targetUrl) // 设置目标 URI
                //.contentType(MediaType.APPLICATION_JSON) // 设置内容类型
                .headers(
                        httpHeaders -> {
                            // 复制所有请求头
                            headers.forEach((name, values) -> {
                                values.forEach(value -> httpHeaders.add(name, value));
                            });
                            httpHeaders.add("Authorization", token); // 添加 Authorization 标头
                            //httpHeaders.add("format", "json"); // 添加其他自定义标头
                            // httpHeaders.add("Accept", "application/json"); // 设置接受的内容类型
                        }
                )
                .body(BodyInserters.fromDataBuffers(bodyFlux))
                //.bodyValue(requestBody) // 发送请求体
                .retrieve()
                .onStatus(status -> !status.is2xxSuccessful(),
                        response -> response.bodyToMono(String.class)
                                .flatMap(error -> {
                                    return Mono.error(new RuntimeException("请求转发失败: " + error));
                                }))
                .bodyToMono((Class<T>) Object.class); // 返回指定类型的 Mono
    }

    // GET 请求转发方法
    public <T> Mono<T> forwardGetRequest(String targetUrl, HttpHeaders headers, String token) {
        return docusignWebClient.get()
                .uri(targetUrl) // 设置目标 URI
                .headers(
                        httpHeaders -> {
                            // 复制所有请求头
                            headers.forEach((name, values) -> {
                                values.forEach(value -> httpHeaders.add(name, value));
                            });
                            httpHeaders.add("Authorization", token); // 添加 Authorization 标头
                            // httpHeaders.add("format", "json"); // 添加其他自定义标头
                            //httpHeaders.add("Accept", "application/json"); // 设置接受的内容类型
                        }
                ) // 添加请求头
                .exchangeToMono(response -> {
                    if (response.statusCode().is2xxSuccessful()) {
                        // 类型动态匹配
                        if (response.headers().contentType()
                                .map(MediaType.APPLICATION_PDF::includes).orElse(false)) {
                            return response.bodyToMono(byte[].class).map(body -> (T) body);
                        } else {
                            return response.bodyToMono(Object.class).map(body -> (T) body);
                        }
                    } else {
                        // 直接传递异常到 Mono.error
                        return response.createException()
                                .flatMap(ex -> Mono.error(ex));
                    }
                });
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

    private RSAPrivateKey readPrivateKeyFromResource() throws Exception {
        // 通过类加载器获取资源流
        try (InputStream keyStream = getClass().getClassLoader().getResourceAsStream("private_key.pem")) {
            if (keyStream == null) {
                throw new RuntimeException("私钥文件未找到，请确认resources目录下存在private_key.pem文件");
            }

            // 使用StringBuilder构建PEM内容
            StringBuilder pemContent = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(keyStream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    // 跳过PEM文件的头尾标记行
                    if (!line.startsWith("-----BEGIN") && !line.startsWith("-----END")) {
                        pemContent.append(line);
                    }
                }
            }

            return parsePrivateKey(pemContent.toString());
        } catch (IOException e) {
            throw new RuntimeException("读取私钥流失败: " + e.getMessage(), e);
        }
    }

    private RSAPrivateKey readPrivateKeyFromFile(String classpathPath) throws Exception {
        log.info("开始加载类路径私钥资源: {}", classpathPath);

        ClassPathResource resource = new ClassPathResource(classpathPath);

        try (InputStream inputStream = resource.getInputStream()) {
            log.debug("成功打开资源流，开始读取内容...");

            String pemContent = StreamUtils.copyToString(inputStream, StandardCharsets.UTF_8);
            log.debug("读取到PEM内容 (长度: {} 字符)", pemContent.length());

            return parsePrivateKey(pemContent);
        } catch (IOException e) {
            String errorMsg = "私钥资源读取失败: " + classpathPath;
            log.error(errorMsg, e);
            throw new IOException(errorMsg, e);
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

