# DARKNET / OpenManager UI Port — Source Audit

Target: `johntezali56/Managermp`
Working branch: `feature/darknet-advance-ui`
Reference: `johntezali56/OpenManager-Darknet` (`feature/native-elf-analysis`)

## 1. Existing DARKNET architecture

- `app/src/main/java/io/github/abdurazaaqmohammed/ui/main/MainActivity.java` is the main Java host. It owns the existing file panes, drawer, navigation history, bottom-bar actions, and DARKNET tool integrations.
- `app/src/main/java/io/github/abdurazaaqmohammed/feature/files/MainSettingsActivity.java` is already a substantial settings host. It supports six existing settings page layouts, tabbed and unified presentation, a shared searchable settings controller, page attachment, scroll restoration, and category quick-jump chips.
- Settings pages are currently:
  - `settings_page_files.xml`
  - `settings_page_root.xml`
  - `settings_page_general.xml`
  - `settings_page_behavior.xml`
  - `settings_page_other.xml`
  - `settings_page_appearance.xml`
- `activity_main.xml` already contains the dual-pane file-list structure and DARKNET's existing top and bottom bars. This must be evolved in place rather than replaced.

## 2. Reference UI structure

- `SettingsFragment.kt` builds the settings toolbar, rounded search pill, clear-search action, horizontal quick-jump chip row, active-chip styling, and preference filtering.
- `settings_fragment.xml` defines the collapsing app bar and the search/chip header above the preference fragment.
- `SettingsPreferenceFragment.kt` loads the real preference hierarchy from `res/xml/settings.xml`, wires preference callbacks, theme presets, thumbnail/performance controls, editor settings, backup/restore and system integrations.
- `OpenManagerPalette.kt` centralizes light, dark and AMOLED surface/text/accent colours, including dual-panel contrast semantics.
- Reference navigation is implemented separately by `NavigationFragment.kt` and its navigation adapter/data source; the corresponding drawer layout and row resources are `navigation_fragment.xml`, `navigation_item.xml`, and `navigation_divider_item.xml`.

## 3. Initial parity findings

- DARKNET already has a searchable settings implementation and a unified/tabbed layout switch. Do not create a second settings activity or duplicate its controller.
- DARKNET currently exposes five quick-jump chips (Performance, Appearance, Root & Security, Files, Editor), while the reference exposes eight (Performance, Appearance, Root, Files, Editor, APK, Network, System).
- DARKNET's existing settings pages and callbacks contain project-specific controls; these must remain intact while the visual hierarchy and missing reference interactions are ported.
- The reference settings screen uses a collapsing header and a rounded search pill with horizontally scrollable, stateful category chips. The target's current search UI is dynamically composed in Java, so parity work belongs in the existing `MainSettingsActivity` implementation and its existing search controller.
- The target main screen is a custom Java `MyDrawerLayout` host with two file panes and DARKNET-specific actions. The OpenManager drawer should be mapped to these existing callbacks and data sources, not copied as a separate navigation stack.

## 4. Implementation sequence from this audit

1. Complete a resource/callback map for the reference drawer, bottom bar, and file-list interactions against DARKNET's existing Java host.
2. Finish settings parity in the existing settings activity: category coverage, category-to-section navigation, theme/performance controls, and search/header behaviour.
3. Port the drawer's visual hierarchy and storage summaries while retaining every DARKNET destination and action.
4. Align the five-action bottom bar with existing navigation history, add, panel-swap, and home callbacks.
5. Verify settings persistence, drawer destinations, dual-pane behaviour, and tool entry points before running the Android build.

## 5. Guardrails

- Keep all changes on `feature/darknet-advance-ui`.
- Preserve package/application ID `com.darknet.tool`, signing configuration, existing preference keys, and existing DARKNET tools.
- Do not replace the project with the reference application.
- Build only after the complete UI port is ready; stop at the first build failure and report its exact cause.
