package at.elitezettl.kanban.board;

import java.util.HashMap;
import java.util.Map;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class BoardAccessRepository implements PanacheRepositoryBase<BoardAccessEntity, String> {

    /** Every protected board with its role, by board name. */
    public Map<String, String> roles() {
        Map<String, String> roles = new HashMap<>();
        listAll().forEach(access -> roles.put(access.board, access.role));
        return roles;
    }
}
