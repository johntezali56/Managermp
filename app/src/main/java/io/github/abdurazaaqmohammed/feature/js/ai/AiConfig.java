package io.github.abdurazaaqmohammed.feature.js.ai;

/** One provider's saved settings. Cloudflare uses accountId and apiToken; the others use apiKey. */
public final class AiConfig {
    public final AiProvider provider;
    public final String accountId;
    public final String apiKey;
    public final String model;

    public AiConfig(AiProvider provider, String accountId, String apiKey, String model) {
        this.provider = provider;
        this.accountId = accountId == null ? "" : accountId.trim();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        String m = model == null ? "" : model.trim();
        this.model = m.isEmpty() ? provider.defaultModel : m;
    }

    /** True when every field this provider needs is filled in. */
    public boolean isComplete() {
        if (apiKey.isEmpty()) return false;
        return provider != AiProvider.CLOUDFLARE || !accountId.isEmpty();
    }
}
