package com.beigene.beone.gateway.filter.docusign;

import com.beigene.beone.gateway.filter.AbstractValidatorGatewayFilterFactory;
import com.docusign.esign.client.ApiClient;
import com.docusign.esign.client.auth.OAuth;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.HttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.json.JSONObject;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.NettyWriteResponseFilter;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.KeyFactory;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.*;

@Slf4j
@Component
public class DocuSignTokenFilter implements GlobalFilter, Ordered {

    private static final String CLIENT_ID = "b9b12c61-234e-4a47-8ea0-32e7c7fe1e2d";
    private static final String USER_EMAIL = "6b5881fe-8298-4c50-9c2e-85d04c513a67";
    private static final String PRIVATE_KEY = "-----BEGIN RSA PRIVATE KEY-----MIIEowIBAAKCAQEAnocNi9VvQaHEU3eIS5DGWWeIrjFT0RxBekMACcPgp3BvFl4RYpxf9jU/Om5JH/wgS3sISOUp/XWC2y9w7hkXqnvJOzj2mJBqAEjjfzdGxRMY5+jyfY877YhMZDOopk7x8gK3WT+GQz6b+iIk/KudjwiETEeg73T/AvbwdQRIFiYa46A6GEAlFZS2Bf1iE8/aJ3J7BUbb2EsQg3UyI79H30xi/bsNrJcTQp4T2G3gnm3dWc+RefEes9W9RPT59WgbIDLcBfvdINvbZHe7TB3uI+TLuJmf3HokIMm0HeXor1tyrk+E9RZ04HNGKluug/t21yWvk4EbZ3vFR8OrdU2ssQIDAQABAoIBADRY8l8vfoqUqWjKeuZBC05wgtDKlxvhEboWr8eJuAByfyxKqcD/VCzQDm30Bw+ZyOxD10uC6Oe6SxinxMnK3Wa9c4ir2botTeOELiNPFH51PO8vnAtcJfTc4iTgbhtkzD4XKYY+FM7VuNnTNpV88g1OSamKqZkI8ECBXIu3ezpcm3wbHPX8hUbmi0D9gIY/RAngEQ8L1pcM/qBFXOQ+ISlo1ijJ2kkEu3wjNsWNr+s9F7G9bk399M10usPLXwZ10SAdtixxPBSZ1QTSvFOH2e+ePB92kivznEYDGHdAoJH3UHbywsVq6HSxwFMsgdhkRtcLhp7KnCVI3vJ/fjDCXIUCgYEA1/5LWmX8gtjkRCppaZkz4T4171CZ6eWb7wo9kAqV+Q5ir+AP0FxrwxRlWw5T14DouzR18AcAdWs95KGd/I00y63YYybt9XTC58ULUIhTJgOuZqgizS05eev9wi+1yCz6gRVZf9sWIFTwh94uyAFrL1kXFGtsOVig6GbkijhCGl8CgYEAu+PqsT26IzVAK4yeonhpVs+o/JGXPhJME0BdiFy4A1CBOj9e502aHPwFazcLhvUTQKfo4lcOG2ih+DdiE36YaMYzvUFXBzMVcVyLAZAVbnojNedxhBJx1kZ0HjEhJChVrVOyfT0jbfiWTxccVsu9IjPMslajrSuHeYHRMtBfsu8CgYAZ1dnviylkAUt0d9o5/lA9TfKnmG2Ak61OL1xjwVBlBPp67QMXOibNo7/n31PaABpWYhUFS+EbKmOx2D8MeVtqTXYHjh2CcZ/qlyAeVuATOPeAYfYfspwgYEDvHEPTGMYx8HrPF0aTQXWv2ryfwcOvWymukJbWWSqOAdiuS8JkYwKBgB6BEklUTDQLIS/w1JBsHC4L6NOYj4V0UwWNHaJV60oed9yNDUtgPfUWtYqClUyD3WxR1m1o1NF+W02BMFsZ4oSgKSZAxXBVytVswOSwD8qv6aeGu9dFZ1XyekeskkTch4xsWj4a/vWLtluA1QkCauJypnkNt+UVfBkuCljFm8PhAoGBAJA7eWwsTwcxFzENsNFKQSAHJTwm4kK0vdfBy+Sn90Uz3ejLseA8nB/65fpms6XAkj5hUQhlovzmvc5LEolhaSJ0vuQ82KC4ZHJ/UsErqwPhc93pmuOazwRdfHgerTTBt/lKXUtTvo3pHhXhLlBLeuJr/lDKu4HuiGxmCPnk+M5b-----END RSA PRIVATE KEY-----";


    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        long endTime = System.currentTimeMillis();
        String path = exchange.getRequest().getURI().getPath();
        if (!path.startsWith("/out/")) {
            return chain.filter(exchange);
        }


        try {
            /*Properties prop = new Properties();
            String fileName = "app.config";
            FileInputStream fis = new FileInputStream(fileName);
            prop.load(fis);*/

            ApiClient apiClient = new ApiClient();
            apiClient.setOAuthBasePath("account-d.docusign.com");
            ArrayList<String> scopes = new ArrayList<String>();
            scopes.add("signature");
            scopes.add("impersonation");

            byte[] privateKeyBytes = getRSAPrivateKey(PRIVATE_KEY).getEncoded();
            PrivateKey privateKey = getRSAPrivateKey(PRIVATE_KEY);

            OAuth.OAuthToken oAuthToken = apiClient.requestJWTUserToken(
                    CLIENT_ID,
                    USER_EMAIL,
                    scopes,
                    privateKeyBytes,
                    3600);
            String accessToken = oAuthToken.getAccessToken();
        } catch (Exception e) {
            log.error("Error obtaining DocuSign access token", e);
        }
        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return NettyWriteResponseFilter.WRITE_RESPONSE_FILTER_ORDER + 2;
    }

    /**
     * 将PKCS#8格式的RSA私钥字符串转换为PrivateKey对象
     */
    private PrivateKey getRSAPrivateKey(String privateKeyPEM) throws Exception {
        try {
            // 处理PEM格式私钥，去除页眉页脚和换行符
            String privateKeyContent = privateKeyPEM
                    .replace("-----BEGIN RSA PRIVATE KEY-----", "")
                    .replace("-----END RSA PRIVATE KEY-----", "")
                    .replaceAll("\\s+", "");

            // Base64解码
            byte[] privateKeyBytes = Base64.getDecoder().decode(privateKeyContent);

            // 生成PrivateKey对象
            PKCS8EncodedKeySpec keySpec = new PKCS8EncodedKeySpec(privateKeyBytes);
            KeyFactory keyFactory = KeyFactory.getInstance("RSA");
            return keyFactory.generatePrivate(keySpec);
        } catch (NoSuchAlgorithmException e) {
            log.error("RSA algorithm not found", e);
            throw e;
        } catch (Exception e) {
            log.error("Error converting private key", e);
            throw e;
        }
    }
}
