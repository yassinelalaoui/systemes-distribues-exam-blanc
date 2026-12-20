package ma.glsid.business;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;
import org.apache.kafka.common.serialization.Serdes;
import org.apache.kafka.streams.*;
import org.apache.kafka.streams.kstream.*;
import org.apache.kafka.streams.state.*;
import org.axonframework.config.ProcessingGroup;
import org.axonframework.eventhandling.EventHandler;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.annotation.EnableKafkaStreams;
import org.springframework.web.bind.annotation.*;

public final class Analytics {
    @Configuration
    @ConditionalOnProperty(name="service.role",havingValue="order")
    @ProcessingGroup("publish-orders")
    public static class Publisher {
        private final KafkaTemplate<Object,Object> kafka;
        private final ObjectMapper json;
        public Publisher(KafkaTemplate<Object,Object> kafka,ObjectMapper json) { this.kafka=kafka; this.json=json; }
        @EventHandler public void on(Domain.Recorded event) throws Exception {
            if (event.creation() && event.kind().equals("order")) {
                String value=json.writeValueAsString(Map.of("id",event.id(),"total",event.data().get("total")));
                kafka.send("orders-created","orders",value).get();
            }
        }
    }
    @Configuration
    @EnableKafkaStreams
    @ConditionalOnProperty(name="service.role",havingValue="analytics")
    public static class Streams {
        @Bean KStream<String,String> orders(StreamsBuilder builder,ObjectMapper json) {
            KStream<String,String> stream=builder.stream("orders-created",Consumed.with(Serdes.String(),Serdes.String()));
            stream.groupBy((key,value)->"orders",Grouped.with(Serdes.String(),Serdes.String()))
                .windowedBy(TimeWindows.ofSizeWithNoGrace(Duration.ofSeconds(5)))
                .aggregate(()->"0,0", (key,value,acc)-> {
                    try {
                        String[] parts=acc.split(",");
                        BigDecimal total=new BigDecimal(parts[1]).add(new BigDecimal(json.readTree(value).get("total").asText()));
                        return (Long.parseLong(parts[0])+1)+","+total.toPlainString();
                    } catch(Exception e) { throw new IllegalArgumentException(e); }
                },Materialized.<String,String,WindowStore<org.apache.kafka.common.utils.Bytes,byte[]>>as("order-windows")
                    .withKeySerde(Serdes.String()).withValueSerde(Serdes.String()));
            return stream;
        }
    }
    @RestController
    @ConditionalOnProperty(name="service.role",havingValue="analytics")
    public static class Windows {
        private final org.springframework.kafka.config.StreamsBuilderFactoryBean factory;
        public Windows(org.springframework.kafka.config.StreamsBuilderFactoryBean factory) { this.factory=factory; }
        @GetMapping("/api/analytics")
        public List<Map<String,Object>> windows() {
            KafkaStreams streams=factory.getKafkaStreams();
            if (streams==null || streams.state()!=KafkaStreams.State.RUNNING) return List.of();
            ReadOnlyWindowStore<String,String> store=streams.store(StoreQueryParameters.fromNameAndType("order-windows",QueryableStoreTypes.windowStore()));
            List<Map<String,Object>> result=new ArrayList<>();
            try (var it=store.all()) {
                while(it.hasNext()) {
                    var entry=it.next(); String[] values=entry.value.split(",");
                    result.add(Map.of("debut",entry.key.window().start(),"fin",entry.key.window().end(),
                        "nombre",Long.parseLong(values[0]),"total",new BigDecimal(values[1])));
                }
            }
            return result;
        }
    }
}
