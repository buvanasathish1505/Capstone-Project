package com.capstone.fraudcase.application;

import com.capstone.fraudcase.domain.Enums.ProcessorMode;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Mode-based selection between interchangeable {@link FraudCaseProcessor} implementations. */
@Component
public class ProcessorRegistry {

    private final Map<ProcessorMode, FraudCaseProcessor> byMode = new EnumMap<>(ProcessorMode.class);

    public ProcessorRegistry(List<FraudCaseProcessor> processors) {
        processors.forEach(p -> byMode.put(p.mode(), p));
    }

    public FraudCaseProcessor get(ProcessorMode mode) {
        FraudCaseProcessor p = byMode.get(mode);
        if (p == null) {
            throw new IllegalStateException("No processor for mode " + mode);
        }
        return p;
    }
}
