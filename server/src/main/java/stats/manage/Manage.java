package stats.manage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import stats.config.StatsProperties;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The metadata of the providers in Manage, or in the mock JSON files of stats.manage.mock-location.
 * <p>
 * A provider is returned as {"id": entity id, "state", "manage_id", "present_in_manage": true, "name_{lang}" for
 * every supported language (the entity id when there is no name) and the requested metadata fields without the
 * metaDataFields. prefix}, like the Python server did.
 */
@Component
public class Manage {

    private static final Logger LOG = LoggerFactory.getLogger(Manage.class);
    private static final String INSTITUTION_TYPE = "metaDataFields.coin:institution_type";

    private final StatsProperties properties;
    private final ObjectMapper objectMapper;
    private final ResourceLoader resourceLoader;
    private final RestClient restClient;

    public Manage(StatsProperties properties, ObjectMapper objectMapper, ResourceLoader resourceLoader,
                  RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.resourceLoader = resourceLoader;
        StatsProperties.Manage manage = properties.manage();
        this.restClient = restClientBuilder
                .baseUrl(manage.url())
                .defaultHeaders(headers -> headers.setBasicAuth(manage.user(), manage.password()))
                .build();
    }

    public List<String> languages() {
        return properties.languages();
    }

    public List<Map<String, Object>> serviceProviders() {
        List<Map<String, Object>> result = new ArrayList<>(data("saml20_sp", List.of(), Map.of()));
        result.addAll(data("oidc10_rp", List.of(), Map.of()));
        return result;
    }

    public List<Map<String, Object>> identityProviders() {
        return data("saml20_idp", List.of(INSTITUTION_TYPE), Map.of());
    }

    public List<Map<String, Object>> identityProvidersByInstitutionType(String institutionType) {
        return data("saml20_idp", List.of(INSTITUTION_TYPE), Map.of(INSTITUTION_TYPE, institutionType));
    }

    public List<Map<String, Object>> connectedIdentityProviders() {
        return data("saml20_idp", List.of("metaDataFields.coin:publish_in_edugain",
                "metaDataFields.coin:guest_qualifier", INSTITUTION_TYPE), Map.of());
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> data(String entityType, List<String> requestedFields,
                                           Map<String, Object> searchFields) {
        boolean mock = properties.manage().mock();
        List<Map<String, Object>> providers = mock ? mockProviders(entityType) : search(entityType, requestedFields,
                searchFields);
        LOG.info("Retrieved {} {} from Manage with mock is {}", providers.size(), entityType, mock);
        List<String> languages = properties.languages();
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> provider : providers) {
            if (!(provider.get("data") instanceof Map<?, ?> rawData)) {
                continue;
            }
            Map<String, Object> data = (Map<String, Object>) rawData;
            Map<String, Object> metadata = data.get("metaDataFields") instanceof Map<?, ?> fields ?
                    (Map<String, Object>) fields : Map.of();
            if (mock && !matches(metadata, searchFields)) {
                continue;
            }
            Object entityId = data.get("entityid");
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("id", entityId);
            res.put("state", data.get("state"));
            res.put("manage_id", provider.get("_id"));
            res.put("present_in_manage", true);
            languages.forEach(lang -> res.put("name_" + lang,
                    Objects.requireNonNullElse(metadata.get("name:" + lang), entityId)));
            requestedFields.forEach(field -> {
                String key = field.substring("metaDataFields.".length());
                if (metadata.containsKey(key)) {
                    res.put(key, metadata.get(key));
                }
            });
            result.add(res);
        }
        return result;
    }

    private List<Map<String, Object>> search(String entityType, List<String> requestedFields,
                                             Map<String, Object> searchFields) {
        Map<String, Object> body = new LinkedHashMap<>(searchFields);
        body.put("REQUESTED_ATTRIBUTES", requestedFields);
        List<Map<String, Object>> providers = restClient.post()
                .uri("/manage/api/internal/search/{type}", entityType)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
        return providers == null ? List.of() : providers;
    }

    /** The search of Manage on metadata fields, for the mock files */
    private static boolean matches(Map<String, Object> metadata, Map<String, Object> searchFields) {
        return searchFields.entrySet().stream().allMatch(entry -> Objects.equals(
                metadata.get(entry.getKey().substring("metaDataFields.".length())), entry.getValue()));
    }

    private List<Map<String, Object>> mockProviders(String entityType) {
        Resource resource = resourceLoader.getResource(properties.manage().mockLocation() + entityType + ".json");
        if (!resource.exists()) {
            return List.of();
        }
        try (InputStream inputStream = resource.getInputStream()) {
            return objectMapper.readValue(inputStream, new TypeReference<>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
