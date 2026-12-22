package com.capstone.fraudcase.domain;

import java.util.List;

/**
 * Short, deterministic investigation plan created from the intake before any tool is called.
 *
 * @param initialIntent  intent derived from the claimed issue and statement
 * @param steps          human-readable plan steps
 * @param requiredTools  tools the orchestrator always executes (deterministic evidence gathering)
 * @param optionalTools  tools the model may additionally select in LLM mode
 * @param policyQuery    retrieval query used to ground the recommendation
 */
public record InvestigationPlan(String initialIntent, List<String> steps, List<String> requiredTools,
                                List<String> optionalTools, String policyQuery) {
}
