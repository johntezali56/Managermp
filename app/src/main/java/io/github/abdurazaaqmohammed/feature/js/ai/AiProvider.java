package io.github.abdurazaaqmohammed.feature.js.ai;

/** The AI services the JavaScript deobfuscator can use for its cleanup stage. */
public enum AiProvider {
    CLOUDFLARE("cloudflare", "@cf/meta/llama-3.3-70b-instruct-fp8-fast"),
    GEMINI("gemini", "gemini-2.5-flash"),
    GROK("grok", "grok-4");

    public final String id;
    public final String defaultModel;

    AiProvider(String id, String defaultModel) {
        this.id = id;
        this.defaultModel = defaultModel;
    }

    public static AiProvider fromId(String id) {
        for (AiProvider p : values()) if (p.id.equals(id)) return p;
        return null;
    }
}
