package at.elitezettl.kanban.lane;

import java.util.Optional;

import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class LaneRepository implements PanacheRepository<LaneEntity> {

    public Optional<LaneEntity> findByUsername(String username) {
        return find("username", username).firstResultOptional();
    }

    public Optional<LaneEntity> findByKeycloakId(String keycloakId) {
        return find("keycloakId", keycloakId).firstResultOptional();
    }
}
