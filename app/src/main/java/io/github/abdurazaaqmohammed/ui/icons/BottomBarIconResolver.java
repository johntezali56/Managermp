package io.github.abdurazaaqmohammed.ui.icons;

import io.github.abdurazaaqmohammed.MPManager.R;

/** Bottom bar icon per action in the chosen "App icons" preset (OpenManager's art). */
public final class BottomBarIconResolver {
    public static final String ACTION_BACK = "back";
    public static final String ACTION_FORWARD = "forward";
    public static final String ACTION_ADD = "add";
    public static final String ACTION_SWAP = "swap";
    public static final String ACTION_HOME = "home";

    private BottomBarIconResolver() {}

    private static int[] row(int classic, int d3, int modern, int simple, int linear) {
        return new int[]{classic, d3, modern, simple, linear};
    }

    public static int resolve(String actionKey, String navStyle) {
        int[] r;
        if (ACTION_BACK.equals(actionKey)) {
            r = row(R.drawable.ic_bar_prev, R.drawable.ui3d_bar_back, R.drawable.uimodern_bar_back, R.drawable.uisimple_bar_back, R.drawable.uilucide_bar_back);
        } else if (ACTION_FORWARD.equals(actionKey)) {
            r = row(R.drawable.ic_bar_next, R.drawable.ui3d_bar_forward, R.drawable.uimodern_bar_forward, R.drawable.uisimple_bar_forward, R.drawable.uilucide_bar_forward);
        } else if (ACTION_ADD.equals(actionKey)) {
            r = row(R.drawable.ic_bar_add_circle, R.drawable.ui3d_bar_add, R.drawable.uimodern_bar_add, R.drawable.uisimple_bar_add, R.drawable.uilucide_bar_add);
        } else if (ACTION_SWAP.equals(actionKey)) {
            r = row(R.drawable.ic_bar_sync_swap, R.drawable.ui3d_bar_swap, R.drawable.uimodern_bar_swap, R.drawable.uisimple_bar_swap, R.drawable.uilucide_bar_swap);
        } else {
            r = row(R.drawable.ic_bar_home_amber, R.drawable.ui3d_bar_home, R.drawable.uimodern_bar_home, R.drawable.uisimple_bar_home, R.drawable.uilucide_bar_home);
        }
        return r[SidebarIconResolver.column(navStyle)];
    }
}
