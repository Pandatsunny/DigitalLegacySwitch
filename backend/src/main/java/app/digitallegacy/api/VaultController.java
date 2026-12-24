package app.digitallegacy.api;

import app.digitallegacy.domain.InputRules;
import app.digitallegacy.domain.Vault;
import app.digitallegacy.service.VaultService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Set;

@RestController
@RequestMapping("/api/v1/vaults")
public class VaultController {
    private final VaultService vaults;
    public VaultController(VaultService vaults) { this.vaults = vaults; }
    public record CreateVault(@NotNull String name) { }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    Vault create(Authentication authentication, @RequestHeader("Idempotency-Key") String key,
                 @Valid @RequestBody CreateVault input, HttpServletRequest request) {
        InputRules.require(request.getParameterMap().isEmpty());
        return vaults.create(InputRules.uuid(authentication.getName()), InputRules.uuid(key), input.name());
    }

    @GetMapping("/{id}")
    Vault get(Authentication authentication, @PathVariable String id, HttpServletRequest request) {
        InputRules.require(request.getParameterMap().isEmpty());
        return vaults.find(InputRules.uuid(authentication.getName()), InputRules.uuid(id));
    }

    @GetMapping
    VaultService.Page list(Authentication authentication, @RequestParam(defaultValue = "20") int limit,
                           @RequestParam(required = false) String cursor, HttpServletRequest request) {
        InputRules.require(Set.of("limit", "cursor").containsAll(request.getParameterMap().keySet()));
        InputRules.require(request.getParameterMap().values().stream().allMatch(values -> values.length == 1));
        return vaults.list(InputRules.uuid(authentication.getName()), limit, cursor);
    }
}
