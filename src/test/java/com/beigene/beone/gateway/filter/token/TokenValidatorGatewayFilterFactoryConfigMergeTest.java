package com.beigene.beone.gateway.filter.token;

import com.beigene.beone.gateway.filter.token.aad.AadAuthenticationProperties;
import org.junit.Test;

import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TokenValidatorGatewayFilterFactoryConfigMergeTest {

    @Test
    public void shouldUseGlobalDefaultsWhenRouteConfigIsNull() {
        AadAuthenticationProperties global = buildGlobalConfig("/global/**", "/shared/**");
        TokenValidatorGatewayFilterFactory factory = new TokenValidatorGatewayFilterFactory(global, null);

        TokenValidatorConfig merged = factory.buildMergedConfig(null);

        assertEquals(Boolean.TRUE, merged.getEnabled());
        assertEquals(global.getIgnoreUrls(), merged.getIgnoreUrls());
        assertTrue(factory.isIgnoredByRouteConfig("/global/ping", null));
        assertFalse(factory.isIgnoredByRouteConfig("/route/ping", null));
    }

    @Test
    public void shouldOverrideGlobalWithRouteConfig() {
        AadAuthenticationProperties global = buildGlobalConfig("/global/**", "/shared/**");
        TokenValidatorGatewayFilterFactory factory = new TokenValidatorGatewayFilterFactory(global, null);

        TokenValidatorConfig route = new TokenValidatorConfig();
        route.setEnabled(Boolean.FALSE);
        route.setIgnoreUrls(toSet("/route/**"));

        TokenValidatorConfig merged = factory.buildMergedConfig(route);

        assertEquals(Boolean.FALSE, merged.getEnabled());
        assertEquals(toSet("/route/**"), merged.getIgnoreUrls());
        assertTrue(factory.isIgnoredByRouteConfig("/route/ping", route));
        assertFalse(factory.isIgnoredByRouteConfig("/global/ping", route));
    }

    @Test
    public void shouldNotPolluteIgnoreRulesAcrossRoutes() {
        AadAuthenticationProperties global = buildGlobalConfig("/global/**");
        TokenValidatorGatewayFilterFactory factory = new TokenValidatorGatewayFilterFactory(global, null);

        TokenValidatorConfig routeA = new TokenValidatorConfig();
        routeA.setIgnoreUrls(toSet("/route-a/**"));

        TokenValidatorConfig routeB = new TokenValidatorConfig();
        routeB.setIgnoreUrls(toSet("/route-b/**"));

        assertTrue(factory.isIgnoredByRouteConfig("/route-a/demo", routeA));
        assertFalse(factory.isIgnoredByRouteConfig("/route-b/demo", routeA));

        assertTrue(factory.isIgnoredByRouteConfig("/route-b/demo", routeB));
        assertFalse(factory.isIgnoredByRouteConfig("/route-a/demo", routeB));
    }

    private AadAuthenticationProperties buildGlobalConfig(String... ignoreUrls) {
        AadAuthenticationProperties global = new AadAuthenticationProperties();
        global.setIgnoreUrls(toSet(ignoreUrls));
        return global;
    }

    private Set<String> toSet(String... values) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String value : values) {
            set.add(value);
        }
        return set;
    }
}
