import com.beigene.beone.framework.constant.model.User;
import com.beigene.beone.gateway.util.JsonUtil;
import org.junit.Test;
import org.springframework.http.server.PathContainer;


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
}
