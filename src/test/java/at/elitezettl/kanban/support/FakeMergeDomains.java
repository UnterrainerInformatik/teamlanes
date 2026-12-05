package at.elitezettl.kanban.support;

import java.util.List;

import at.elitezettl.kanban.lane.MergeDomains;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;

/**
 * The configured merge domains, replaceable by a test until the next {@link TestData#reset()}.
 */
@Alternative
@Priority(1)
@ApplicationScoped
public class FakeMergeDomains extends MergeDomains {

    private volatile List<String> override;

    public void set(String... domains) {
        override = List.of(domains);
    }

    public void reset() {
        override = null;
    }

    @Override
    public List<String> list() {
        return override != null ? override : super.list();
    }
}
