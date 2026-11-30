package org.dual.resurrection.assistant.domain;

/** Lo stato di una proposta: da decidere, accettata o scartata. Si passa da PENDING una volta sola. */
public enum ProposalStatus {
    PENDING, ACCEPTED, DISMISSED
}
