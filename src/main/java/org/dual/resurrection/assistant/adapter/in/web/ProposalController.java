package org.dual.resurrection.assistant.adapter.in.web;

import com.trenolab.hexa.core.authz.port.in.RequiresPermission;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import com.trenolab.hexa.core.web.HtmxEvents;
import jakarta.servlet.http.HttpServletResponse;
import org.dual.resurrection.assistant.domain.ProposalConflictException;
import org.dual.resurrection.assistant.domain.ProposalNotFoundException;
import org.dual.resurrection.assistant.domain.ProposalRejectedException;
import org.dual.resurrection.assistant.port.in.IProposals;
import org.dual.resurrection.shared.adapter.in.web.NoticeToast;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.server.ResponseStatusException;

/**
 * Le proposte da confermare: la sezione «Da confermare» della pagina Oggi ({@code GET /today/proposals}, caricata da htmx) e i due bottoni, gli stessi della
 * chat ({@code ChatAction}: htmx con {@code hx-swap="none"}, conta solo l'esito). Con htmx un esito riuscito e' 200 senza corpo con l'evento
 * {@code tracker-changed} (la pagina Oggi si ricarica le sezioni); un rifiuto atteso e' 422 con un toast, una proposta gia' decisa nell'altro modo 409 con un toast (il bottone dice «Non riuscito»); una proposta altrui o inesistente e' 404.
 */
@Controller
@RequiresPermission(permission = "tracker:use")
public class ProposalController {

    static final String CHANGED_EVENT = "tracker-changed";

    private final IProposals proposals;
    private final HtmxEvents htmxEvents;
    private final Messages messages;

    public ProposalController(IProposals proposals, HtmxEvents htmxEvents, Messages messages) {
        this.proposals = proposals;
        this.htmxEvents = htmxEvents;
        this.messages = messages;
    }

    @GetMapping("/today/proposals")
    public String pending(Model model) {
        model.addAttribute("proposals", proposals.pending());
        return "fragments/app/proposals :: pending";
    }

    @PostMapping("/proposals/{id}/accept")
    public ResponseEntity<Void> accept(@PathVariable long id, HttpServletResponse response, @RequestHeader(value = "HX-Request", required = false) String htmx) {
        return decide(id, true, response, htmx);
    }

    @PostMapping("/proposals/{id}/dismiss")
    public ResponseEntity<Void> dismiss(@PathVariable long id, HttpServletResponse response, @RequestHeader(value = "HX-Request", required = false) String htmx) {
        return decide(id, false, response, htmx);
    }

    private ResponseEntity<Void> decide(long id, boolean accept, HttpServletResponse response, String htmx) {
        try {
            if (accept) {
                proposals.accept(id);
            } else {
                proposals.dismiss(id);
            }
        } catch (ProposalNotFoundException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        } catch (ProposalConflictException e) {
            if (htmx == null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, messages.get(e.messageKey()));
            }
            htmxEvents.addToastHeader(response, new NoticeToast("proposal-" + id, messages.get(e.messageKey())));
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        } catch (ProposalRejectedException e) {
            if (htmx == null) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, messages.get(e.messageKey()));
            }
            htmxEvents.addToastHeader(response, new NoticeToast("proposal-" + id, messages.get(e.messageKey())));
            return ResponseEntity.unprocessableContent().build();
        }
        if (htmx == null) {
            return ResponseEntity.status(HttpStatus.SEE_OTHER).location(ServletUriComponentsBuilder.fromCurrentContextPath().path("/").build().toUri()).build();
        }
        return ResponseEntity.ok().header("HX-Trigger", CHANGED_EVENT).build();
    }
}
