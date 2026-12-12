package com.ecops.service.agent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * Planner 单元测试。
 */
class PlannerTest {

    private Planner planner;

    @BeforeEach
    void setUp() {
        planner = new Planner(
                mock(OrderAgent.class),
                mock(InventoryAgent.class),
                mock(LogisticsAgent.class),
                mock(RiskAgent.class),
                mock(ServiceAgent.class));
    }

    @Test
    void shouldSelectFourAgentsForE1() {
        PlannerResult result = planner.plan(new AgentContext("EC001", "E1"));

        assertFalse(result.manualRequired());
        assertEquals("E1", result.templateCode());
        assertEquals(4, result.agents().size());
        assertEquals(List.of("OrderAgent", "InventoryAgent", "RiskAgent", "ServiceAgent"),
                result.agents().stream().map(PlannedAgent::name).toList());
        assertTrue(result.summary().contains("E1"));
    }

    @Test
    void shouldFallbackToAllFiveAgentsForUnknownType() {
        PlannerResult result = planner.plan(new AgentContext("EC002", "E9"));

        assertTrue(result.manualRequired());
        assertEquals("UNKNOWN", result.templateCode());
        assertEquals(5, result.agents().size());
        assertTrue(result.summary().contains("人工介入"));
    }

    @Test
    void shouldBeCaseInsensitiveForAnomalyType() {
        PlannerResult result = planner.plan(new AgentContext("EC003", "e5"));

        assertEquals("E5", result.templateCode());
        assertEquals(4, result.agents().size());
        assertTrue(result.agents().stream()
                .map(PlannedAgent::name)
                .toList()
                .contains("RiskAgent"));
    }
}
