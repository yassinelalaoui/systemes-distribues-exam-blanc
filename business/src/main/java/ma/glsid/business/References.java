package ma.glsid.business;
import java.util.Map;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;

@Component
public class References {
    private final RestTemplate client;
    public References(@LoadBalanced RestTemplate client) { this.client=client; }
    public Map<String,Object> get(String kind,String id) {
        var authentication=SecurityContextHolder.getContext().getAuthentication();
        HttpHeaders headers=new HttpHeaders();
        if (authentication instanceof JwtAuthenticationToken jwt) headers.setBearerAuth(jwt.getToken().getTokenValue());
        String host=kind.equals("customer")?"customer":"inventory";
        try {
            return client.exchange("http://"+host+"/api/"+kind+"/{id}",HttpMethod.GET,
                new HttpEntity<>(headers),Map.class,id).getBody();
        } catch (HttpClientErrorException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Référence inconnue",e);
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Service de référence indisponible",e);
        }
    }
    @Configuration
    static class Clients {
        @Bean @LoadBalanced RestTemplate restTemplate() { return new RestTemplate(); }
    }
}
