package ma.glsid.gateway;
import org.springframework.context.annotation.*;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
@Configuration
public class Security {
    @Bean SecurityWebFilterChain filterChain(ServerHttpSecurity http) {
        return http.csrf(c->c.disable()).authorizeExchange(a->a.anyExchange().authenticated())
            .oauth2ResourceServer(o->o.jwt(j->{})).build();
    }
}

