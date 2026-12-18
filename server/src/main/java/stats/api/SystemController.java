package stats.api;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import stats.manage.Manage;
import stats.repository.LoginRepository;
import stats.repository.LoginRepository.Login;
import stats.service.RefreshService;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Test data for local development */
@RestController
@RequestMapping("/api/system")
public class SystemController {

    private static final List<String> STATES = List.of("prodaccepted", "testaccepted");

    private final LoginRepository repository;
    private final RefreshService refreshService;
    private final Manage manage;
    private final boolean local;

    public SystemController(LoginRepository repository, RefreshService refreshService, Manage manage,
                            Environment environment) {
        this.repository = repository;
        this.refreshService = refreshService;
        this.manage = manage;
        this.local = environment.acceptsProfiles(Profiles.of("local"));
    }

    /**
     * Inserts 10.000 logins, one per second going back from now, of 50 users at random providers of Manage. The
     * continuous aggregates are refreshed afterwards (in the background).
     */
    @PutMapping("/generate")
    public ResponseEntity<Map<String, Object>> generate() {
        if (!local) {
            throw new UnauthorizedException("Generate not allowed in non-local mode");
        }
        List<Object> sps = manage.serviceProviders().stream().map(p -> p.get("id")).toList();
        List<Object> idps = manage.identityProviders().stream().map(p -> p.get("id")).toList();
        if (sps.isEmpty() || idps.isEmpty()) {
            throw new InvalidInputException("No service or identity providers in Manage");
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        List<Login> logins = new ArrayList<>();
        for (int n = 0; n < 10_000; n++) {
            logins.add(new Login(now.minusSeconds(n), "user_" + (n % 50),
                    (String) sps.get(random.nextInt(sps.size())),
                    (String) idps.get(random.nextInt(idps.size())),
                    STATES.get(random.nextInt(STATES.size()))));
        }
        repository.insert(logins);
        refreshService.refresh("refreshing after generating logins", view -> true, false);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of());
    }
}
