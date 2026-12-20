package ma.glsid.business;

import java.util.Map;
import org.axonframework.commandhandling.CommandHandler;
import org.axonframework.modelling.command.AggregateIdentifier;
import org.axonframework.modelling.command.AggregateLifecycle;
import org.axonframework.eventsourcing.EventSourcingHandler;
import org.springframework.stereotype.Component;
import org.axonframework.spring.stereotype.Aggregate;

public final class Domain {
    private Domain() {}
    public record Create(@org.axonframework.modelling.command.TargetAggregateIdentifier String id,
                         String kind, Map<String,Object> data) {}
    public record Change(@org.axonframework.modelling.command.TargetAggregateIdentifier String id,
                         Map<String,Object> data) {}
    public record Recorded(String id, String kind, Map<String,Object> data, boolean creation) {}

    @Aggregate
    public static class Entity {
        @AggregateIdentifier private String id;
        private String kind;
        private String status;
        protected Entity() {}
        @CommandHandler
        public Entity(Create command) {
            if (command.data() == null || command.kind() == null) throw new IllegalArgumentException("Données requises");
            AggregateLifecycle.apply(new Recorded(command.id(), command.kind(), command.data(), true));
        }
        @CommandHandler
        public void change(Change command) {
            if ("order".equals(kind)) {
                String next = String.valueOf(command.data().get("status"));
                boolean valid = switch (status) {
                    case "CREE" -> next.equals("ACTIVE") || next.equals("ABANDONNE");
                    case "ACTIVE" -> next.equals("EN_PREPARATION") || next.equals("ABANDONNE");
                    case "EN_PREPARATION" -> next.equals("EXPEDIE");
                    case "EXPEDIE" -> next.equals("LIVRE");
                    default -> false;
                };
                if (!valid) throw new IllegalArgumentException("Transition de statut interdite");
            }
            AggregateLifecycle.apply(new Recorded(id, kind, command.data(), false));
        }
        @EventSourcingHandler
        public void on(Recorded event) {
            id = event.id();
            kind = event.kind();
            if (event.data().containsKey("status")) status = String.valueOf(event.data().get("status"));
        }
    }
}
