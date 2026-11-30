package org.dual.resurrection.assistant.adapter.in.ai;

import com.trenolab.hexa.ai.chat.port.in.IChatPartType;
import org.springframework.stereotype.Component;

/** La scheda di una proposta sotto la risposta della chat (fragment {@code fragments/app/chat-proposal :: card}); i bottoni sono la parte {@code actions}. */
@Component
public class TrackerProposalPartType implements IChatPartType {

    static final String TYPE = "tracker-proposal";

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public String fragment() {
        return "fragments/app/chat-proposal :: card";
    }
}
