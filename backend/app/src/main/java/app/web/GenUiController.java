package app.web;

import application.genui.GenUiService;
import application.genui.Screen;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST adapter for {@code POST /bff/mobile/genui} (ADR-0042): the mobile BFF's generated screens. The account is the
 * caller's (bearer token); the planner never gets it.
 *
 * <p>Pattern: Adapter (driving side), part of the mobile Backend-for-Frontend.
 */
@RestController
@RequestMapping("/api/v1/bff")
public class GenUiController {

    public record GenUiQuestion(String question, String lang) {}

    private final DevAuth auth;
    private final GenUiService genui;

    public GenUiController(DevAuth auth, GenUiService genui) {
        this.auth = auth;
        this.genui = genui;
    }

    @PostMapping("/mobile/genui")
    public Screen ask(@RequestHeader(value = "Authorization", required = false) String authz, @RequestBody GenUiQuestion body) {
        String id = auth.accountId(authz);
        if (body == null || body.question() == null || body.question().isBlank() || body.question().codePointCount(0, body.question().length()) > 500) {
            throw new ApiController.BadRequest("question is required, at most 500 characters");
        }
        if (body.lang() != null && !List.of("ru", "en").contains(body.lang())) {
            throw new ApiController.BadRequest("lang is ru or en");
        }
        return genui.ask(id, body.question(), body.lang());
    }
}
