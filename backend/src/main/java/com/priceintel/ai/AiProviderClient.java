package com.priceintel.ai;

import java.util.List;

public interface AiProviderClient {
    String name();
    boolean configured();
    AiResult generate(String instructions, String prompt);

    record Source(String title, String url) {}
    record AiResult(String text, List<Source> sources, String provider, String model) {}
}
