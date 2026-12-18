package stats.repository;

import java.util.Collection;

/**
 * The providers to count the logins of.
 *
 * @param spEntityId  only this service provider, or null
 * @param idpEntityId only this identity provider, or null
 * @param idpEntityIds only these identity providers (an institution type), or null for no restriction
 * @param state       only logins of service providers in this state
 */
public record Filter(String spEntityId, String idpEntityId, Collection<String> idpEntityIds, ProviderState state) {

    public static Filter all() {
        return new Filter(null, null, null, ProviderState.ALL);
    }
}
