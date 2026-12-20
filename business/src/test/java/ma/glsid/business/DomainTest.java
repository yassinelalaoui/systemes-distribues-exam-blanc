package ma.glsid.business;
import java.util.Map;
import org.axonframework.test.aggregate.AggregateTestFixture;
import org.junit.jupiter.api.Test;

class DomainTest {
    private final AggregateTestFixture<Domain.Entity> fixture=new AggregateTestFixture<>(Domain.Entity.class);
    @Test void createsOrder() {
        var data=Map.<String,Object>of("status","CREE","total",100);
        fixture.givenNoPriorActivity().when(new Domain.Create("order-1","order",data))
            .expectEvents(new Domain.Recorded("order-1","order",data,true));
    }
    @Test void permitsActivation() {
        fixture.given(new Domain.Recorded("order-1","order",Map.of("status","CREE"),true))
            .when(new Domain.Change("order-1",Map.of("status","ACTIVE")))
            .expectEvents(new Domain.Recorded("order-1","order",Map.of("status","ACTIVE"),false));
    }
    @Test void rejectsShippingBeforeActivation() {
        fixture.given(new Domain.Recorded("order-1","order",Map.of("status","CREE"),true))
            .when(new Domain.Change("order-1",Map.of("status","EXPEDIE")))
            .expectException(IllegalArgumentException.class).expectNoEvents();
    }
}
