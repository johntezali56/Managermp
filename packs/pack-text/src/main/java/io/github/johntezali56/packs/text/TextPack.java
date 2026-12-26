package io.github.johntezali56.packs.text;

import io.github.johntezali56.plugins.api.ToolPack;
import io.github.johntezali56.plugins.api.ToolPlugin;

import java.util.Collections;
import java.util.List;

/**
 * Downloadable text & security tools pack.
 */
public class TextPack implements ToolPack {

    @Override
    public String packId() {
        return "text";
    }

    @Override
    public int version() {
        return 1;
    }

    @Override
    public List<ToolPlugin> tools() {
        return Collections.<ToolPlugin>singletonList(new TextSuiteTool());
    }
}
