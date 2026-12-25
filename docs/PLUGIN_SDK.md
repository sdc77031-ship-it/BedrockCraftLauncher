# BedrockCraft Launcher — Plugin SDK (API v1)

BedrockCraft Launcher supports **safe, declarative launcher extensions** (`.bclplugin.json` / `.json`).
Plugins extend the **launcher UI, themes, widgets, quick menus, and catalog feeds** — they are **not** Minecraft Bedrock add-ons (`.mcpack`/`.mcaddon`).

## Security & Isolation Model

- **Zero arbitrary code execution**: DEX, JAR, `.so`, and JavaScript execution are intentionally disallowed.
- **API Version gate**: Only manifests with `"apiVersion": 1` are loaded.
- **Explicit Permissions**: Locally imported plugins start **disabled** with zero granted permissions until the user reviews and approves each permission.
- **Safe-Mode Isolation**: Malformed manifests or invalid hex colors/URLs are rejected or disabled with `safeModeDisabled = true` without affecting Minecraft or saved worlds.
- **HTTPS only**: Optional `catalogFeedUrl` values must start with `https://`.
- **Size limit**: Local manifests must be `<= 256 KB`.

## Supported Plugin Types (`type`)

| Type | Purpose | Typical Permission |
| --- | --- | --- |
| `UI` | Home status banners and layout widgets | `HOME_WIDGET` |
| `THEME` | Custom Material 3 color palettes & corner radius | `THEME_OVERRIDE` |
| `MENU` | Quick action buttons inside the floating In-Game Menu | `QUICK_MENU` |
| `UTILITY` | Diagnostic and shortcut widgets | `HOME_WIDGET`, `READ_SYSTEM_METRICS` |
| `INTEGRATION` | External HTTPS JSON Bedrock catalog feeds | `CATALOG_FEED` |
| `WIDGET` | Custom Home screen shortcut/info cards | `HOME_WIDGET`, `VOICE_STATUS` |

## Permissions (`permissions`)

- `THEME_OVERRIDE` — Apply a custom color scheme & shape radius.
- `HOME_WIDGET` — Display banners or widget cards on Home.
- `QUICK_MENU` — Add shortcut actions to the floating In-Game Menu.
- `HUD_PRESET` — Advertise a recommended HUD preset name.
- `CATALOG_FEED` — Provide a verified HTTPS catalog feed for Forge.
- `VOICE_STATUS` — Display shortcuts linked to the Voice Chat room status.
- `READ_SYSTEM_METRICS` — Link to honest OS RAM/CPU/Thermal diagnostics.

## Allowed Quick Menu Actions

`reset_cps`, `toggle_timer`, `toggle_mute`, `open_forge`, `open_voice`, `open_settings`

## Allowed Widget Target Routes

`versions`, `forge`, `addons`, `plugins`, `voice`, `settings`, `performance`, `servers`, `worlds`

## Example: Theme Plugin

```json
{
  "id": "community.theme.emerald_night",
  "name": "Emerald Night",
  "version": "1.0.0",
  "apiVersion": 1,
  "author": "YourName",
  "description": "Deep night palette with crisp emerald accents.",
  "type": "THEME",
  "permissions": ["THEME_OVERRIDE"],
  "iconHex": "#2EC46A",
  "themeTokens": {
    "id": "emerald_night",
    "name": "Emerald Night",
    "primaryHex": "#2EC46A",
    "secondaryHex": "#14B8A6",
    "bgHex": "#090C10",
    "surfaceHex": "#11161D",
    "surfaceHighHex": "#1B222C",
    "textHex": "#F0F6FC",
    "mutedTextHex": "#8B949E",
    "outlineHex": "#2A3441",
    "cornerRadiusDp": 14,
    "isDark": true
  }
}
```

## Example: Home Widget + Quick Menu Plugin

```json
{
  "id": "community.pack.pvp_helper",
  "name": "PvP Quick Helper",
  "version": "1.0.0",
  "apiVersion": 1,
  "author": "YourName",
  "description": "Adds Reset CPS & Timer actions to the In-Game Menu plus a Home card.",
  "type": "MENU",
  "permissions": ["QUICK_MENU", "HOME_WIDGET"],
  "iconHex": "#319795",
  "homeBannerText": "PvP Helper active — use the floating menu during gameplay.",
  "extraWidgets": [
    {
      "id": "w_pvp",
      "title": "PvP Tools",
      "body": "Open In-Game Menu editor to customize CPS and buttons.",
      "accentHex": "#319795",
      "targetRoute": "plugins"
    }
  ],
  "quickMenuActions": [
    { "id": "a_cps", "label": "Reset CPS", "action": "reset_cps" },
    { "id": "a_tmr", "label": "Timer", "action": "toggle_timer" }
  ]
}
```

## Installing & Testing

1. Save your manifest as `my-plugin.bclplugin.json`.
2. Open **Plugins → Import Local** inside BedrockCraft Launcher.
3. Review the declared permissions, enable the ones you trust, and toggle the plugin **ON**.
4. If a manifest triggers an error, use the disable toggle or **Uninstall** to remove it cleanly.
