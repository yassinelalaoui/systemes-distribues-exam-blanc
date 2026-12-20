package ma.glsid.business;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.axonframework.eventhandling.EventHandler;
import org.axonframework.config.ProcessingGroup;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@ProcessingGroup("views")
public class Views {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final String role;
    public Views(JdbcTemplate db, ObjectMapper json, @Value("${service.role:customer}") String role) {
        this.db=db; this.json=json; this.role=role;
        db.execute("CREATE TABLE IF NOT EXISTS read_view (id VARCHAR(100) PRIMARY KEY, kind VARCHAR(30) NOT NULL, payload TEXT NOT NULL)");
    }
    @EventHandler
    public void on(Domain.Recorded event) throws Exception {
        if (!role.equals(event.kind()) && !(role.equals("inventory") && event.kind().equals("category"))) return;
        Map<String,Object> data = new LinkedHashMap<>();
        List<String> old = db.query("SELECT payload FROM read_view WHERE id=?", (rs,n)->rs.getString(1), event.id());
        if (!old.isEmpty()) data.putAll(json.readValue(old.get(0), Map.class));
        data.putAll(event.data());
        data.put("id",event.id());
        data.put("kind",event.kind());
        String payload=json.writeValueAsString(data);
        if (old.isEmpty()) db.update("INSERT INTO read_view(id,kind,payload) VALUES(?,?,?)",event.id(),event.kind(),payload);
        else db.update("UPDATE read_view SET payload=? WHERE id=?",payload,event.id());
    }
    public List<Map<String,Object>> list(String kind) {
        return db.query("SELECT payload FROM read_view WHERE kind=? ORDER BY id", (rs,n)->decode(rs.getString(1)),kind);
    }
    public Optional<Map<String,Object>> find(String id, String kind) {
        return db.query("SELECT payload FROM read_view WHERE id=? AND kind=?", (rs,n)->decode(rs.getString(1)),id,kind).stream().findFirst();
    }
    private Map<String,Object> decode(String value) {
        try { return json.readValue(value,Map.class); } catch(Exception e) { throw new IllegalStateException(e); }
    }
}
