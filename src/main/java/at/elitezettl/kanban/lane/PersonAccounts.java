package at.elitezettl.kanban.lane;

import java.util.Map;

import jakarta.enterprise.context.ApplicationScoped;

/**
 * Secondary account user name to the main account of the same person, as of the last lane sync. Read on every
 * request, so it is kept in memory and replaced as a whole.
 */
@ApplicationScoped
public class PersonAccounts {

    /** The main account a secondary account stands for. */
    public record MainAccount(String username, String displayName, String email) {
    }

    private volatile Map<String, MainAccount> mainBySecondary = Map.of();

    /** The main account of {@code username}, or {@code null} when it is not a secondary account. */
    public MainAccount mainOf(String username) {
        return username == null ? null : mainBySecondary.get(username);
    }

    void replace(Map<String, MainAccount> mainBySecondary) {
        this.mainBySecondary = Map.copyOf(mainBySecondary);
    }
}
