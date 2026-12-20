package io.github.abdurazaaqmohammed.ui.icons;

import io.github.abdurazaaqmohammed.MPManager.R;

public final class BottomBarIconResolver {
    public static final String ACTION_BACK = "back";
    public static final String ACTION_FORWARD = "forward";
    public static final String ACTION_ADD = "add";
    public static final String ACTION_SWAP = "swap";
    public static final String ACTION_HOME = "home";

    private BottomBarIconResolver() {}

    public static int resolve(String actionKey, String navStyle) {
        boolean isLinear = IconStylePreferences.NAV_LINEAR.equals(navStyle);
        if (actionKey == null) return isLinear ? R.drawable.ic_lin_home : R.drawable.ic_bar_home_amber;
        switch (actionKey) {
            case ACTION_BACK: return isLinear ? R.drawable.ic_lin_back : R.drawable.ic_bar_prev;
            case ACTION_FORWARD: return isLinear ? R.drawable.ic_lin_forward : R.drawable.ic_bar_next;
            case ACTION_ADD: return isLinear ? R.drawable.ic_lin_add : R.drawable.ic_bar_add_circle;
            case ACTION_SWAP: return isLinear ? R.drawable.ic_lin_swap : R.drawable.ic_bar_sync_swap;
            case ACTION_HOME: return isLinear ? R.drawable.ic_lin_home : R.drawable.ic_bar_home_amber;
            default: return isLinear ? R.drawable.ic_lin_home : R.drawable.ic_bar_home_amber;
        }
    }
}
