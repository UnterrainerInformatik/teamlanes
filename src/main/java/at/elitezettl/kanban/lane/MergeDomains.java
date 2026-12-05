package at.elitezettl.kanban.lane;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * The ordered list of mail domains whose accounts may be merged into one person ({@code kanban.person-merge.domains}).
 * The earlier a domain, the more it is the main account. When that property is unset or empty (for example
 * {@code KANBAN_MERGE_DOMAINS=} from Compose), {@code kanban.person-merge.default-domains} applies.
 */
@ApplicationScoped
public class MergeDomains {

    @Inject
    @ConfigProperty(name = "kanban.person-merge.domains")
    Optional<List<String>> configured;

    @Inject
    @ConfigProperty(name = "kanban.person-merge.default-domains")
    List<String> defaults;

    /** The domains, trimmed and lower case, in configured order. */
    public List<String> list() {
        return configured.orElse(defaults).stream()
                .map(domain -> domain.strip().toLowerCase(Locale.ROOT))
                .filter(domain -> !domain.isEmpty())
                .distinct()
                .toList();
    }
}
