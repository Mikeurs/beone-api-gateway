import com.beigene.beone.framework.constant.model.User;
import com.beigene.beone.gateway.util.JsonUtil;
import org.junit.Test;
import org.springframework.http.server.PathContainer;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;


public class PathContainerTest {

    @Test
    public void test() {
        String path = "/beone-management/role/772d0376-7d51-4aa6-8149-ea7245f35016/user/page";
        PathContainer pathContainer = PathContainer.parsePath(path, PathContainer.Options.HTTP_PATH);
        PathContainer appid = pathContainer.subPath(1, 2);
        System.out.println(appid.value());
        pathContainer.elements().forEach(e -> {
            System.out.println(e.value());
        });
    }

    @Test
    public void trest2(){
        User user = User.builder()
                .displayName("Lin Ma")
                .mail("lin1.ma@beigenecorp.net")
                .userId("xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx")
                .build();
        System.out.println(JsonUtil.serialize(user));

    }

    @Test
    public void test3() throws UnsupportedEncodingException {
        String s = "Aurélie Sarrazin-Dreyer";
        String s1 = "Lin Ma(ExT)";

        System.out.println(sanitizeHeaderValue(s));
        System.out.println(sanitizeHeaderValue(s1));
    }

    private String sanitizeHeaderValue(String value) {
        if (value == null) {
            return "";
        }
        String cleaned = value.replaceAll("[\\r\\n]", " ").trim();
        // Normalize diacritics (e.g., é -> e)
        String normalized = Normalizer.normalize(cleaned, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return normalized;
        // Remove any remaining non-ASCII chars
//        String ascii = normalized.replaceAll("[^\\x20-\\x7E]", "");
//        if (ascii.isEmpty()) {
//            // Fallback: Base64 encode original cleaned value to preserve info safely
//            return Base64.getEncoder().encodeToString(cleaned.getBytes(StandardCharsets.UTF_8));
//        }
//        // Ensure we still strip problematic separator characters that may break header parsing
//        String unsafe = "\"(),<>@;:/\\[]?={}\t";
//        String sanitized = ascii.chars().filter(c -> unsafe.indexOf(c) < 0).collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
//        return sanitized;
    }
}
