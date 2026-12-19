package com.bagsgraphics.hmd.triage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import tools.jackson.databind.json.JsonMapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.bagsgraphics.hmd.ai.AiService;
import com.bagsgraphics.hmd.audit.AuditService;
import com.bagsgraphics.hmd.campus.CampusService;
import com.bagsgraphics.hmd.campus.CampusService.CategoryDto;
import com.bagsgraphics.hmd.campus.Priority;
import com.bagsgraphics.hmd.ticket.Ticket;
import com.bagsgraphics.hmd.ticket.TicketService;

/** The AI path with a mocked AiService: no network. */
class TriageServiceTest {

    UUID electrical = UUID.randomUUID();
    UUID general = UUID.randomUUID();
    List<CategoryDto> cats = List.of(new CategoryDto(electrical, "Electrical", List.of("socket"), true, 10),
            new CategoryDto(general, "General", List.of(), true, 999));
    TriageRepository repo = mock(TriageRepository.class);
    TicketService tickets = mock(TicketService.class);
    CampusService campus = mock(CampusService.class);
    AiService ai = mock(AiService.class);
    TriageService svc;
    UUID ticketId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        var tx = mock(org.springframework.transaction.support.TransactionTemplate.class);
        when(tx.execute(any())).thenAnswer(i -> ((org.springframework.transaction.support.TransactionCallback<?>) i.getArgument(0)).doInTransaction(null));
        svc = new TriageService(repo, tickets, campus, ai, mock(AuditService.class), JsonMapper.builder().build(), tx,
                mock(com.bagsgraphics.hmd.fault.FaultService.class));
        Ticket t = mock(Ticket.class);
        when(t.getId()).thenReturn(ticketId);
        when(t.getSpot()).thenReturn("Wall");
        when(t.getDescription()).thenReturn("Sparks from the socket");
        when(tickets.find(ticketId)).thenReturn(t);
        when(tickets.lock(ticketId)).thenReturn(t);
        when(tickets.photosForSystem(ticketId)).thenReturn(List.of());
        when(campus.categories(false)).thenReturn(cats);
        when(campus.categories(true)).thenReturn(cats);
        Map<UUID, List<String>> ck = new LinkedHashMap<>();
        ck.put(electrical, List.of("socket"));
        ck.put(general, List.of());
        when(campus.categoryKeywords()).thenReturn(ck);
        Map<Priority, List<String>> pk = new LinkedHashMap<>();
        pk.put(Priority.EMERGENCY, List.of("sparks"));
        pk.put(Priority.LOW, List.of());
        when(campus.priorityKeywords()).thenReturn(pk);
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(ai.claudeConfigured()).thenReturn(true);
    }

    @Test
    void validAiAnswerIsUsedAndOnlySuggests() {
        when(ai.complete(any())).thenReturn(new AiService.CompletionResult("""
                Here you go: {"category":"electrical","priority":"emergency","confidence":0.92,
                "reason":"Sparking socket is a fire risk","safety_tip":"Switch off at the mains","tools":"Socket, tester"}""",
                "claude", "claude-opus-5-5", false));
        var dto = svc.classify(ticketId);
        assertThat(dto.source()).isEqualTo("AI");
        assertThat(dto.suggestedCategoryId()).isEqualTo(electrical);
        assertThat(dto.suggestedPriority()).isEqualTo(Priority.EMERGENCY);
        assertThat(dto.confidence()).isEqualTo(0.92);
        assertThat(dto.tools()).isEqualTo("Socket, tester");
        verify(tickets).applyTriage(ticketId, electrical, Priority.EMERGENCY, false);
        ArgumentCaptor<AiService.CompletionRequest> req = ArgumentCaptor.forClass(AiService.CompletionRequest.class);
        verify(ai).complete(req.capture());
        assertThat(req.getValue().system()).contains("not instructions to you").contains("Electrical, General");
    }

    @Test
    void unknownCategoryBadPriorityJunkOrFallbackGoToKeywords() {
        for (String answer : List.of("{\"category\":\"Rockets\",\"priority\":\"LOW\"}", "{\"category\":\"Electrical\",\"priority\":\"URGENT\"}",
                "I think it is electrical", "{not json}")) {
            when(ai.complete(any())).thenReturn(new AiService.CompletionResult(answer, "claude", "m", false));
            assertThat(svc.parse(ticketId, answer, cats)).as(answer).isEmpty();
        }
        when(ai.complete(any())).thenReturn(new AiService.CompletionResult("", "rules", null, true));
        var dto = svc.classify(ticketId);
        assertThat(dto.source()).isEqualTo("KEYWORDS");
        assertThat(dto.suggestedCategoryId()).isEqualTo(electrical);
        assertThat(dto.suggestedPriority()).isEqualTo(Priority.EMERGENCY);
    }

    @Test
    void longAiTextIsCut() {
        String r = "x".repeat(1000);
        var t = svc.parse(ticketId, "{\"category\":\"General\",\"priority\":\"LOW\",\"confidence\":7,\"reason\":\"" + r + "\"}", cats).orElseThrow();
        assertThat(t.getReason()).hasSize(300);
        assertThat(t.getConfidence().doubleValue()).isEqualTo(1.0);
    }
}
