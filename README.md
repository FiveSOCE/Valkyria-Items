# ValkyriaItems

Scarce tracked-special-item and voucher system for the Mira Paper server suite.

MiraItems issues uniquely signed custom weapons/items, enforces scarcity limits and integrity checks, and attaches custom combat/utility mechanics to authenticated issued copies.

## Downloads and compatibility

| Server target | Java | Final JAR name | Download |
| --- | --- | --- | --- |
| **Paper 1.18.2** | 17 | `MiraItems_1.18.2.jar` | [Download 1.18.2 JAR](https://github.com/FiveSOCE/Valkyria-Items/releases/download/dev-1.18.2/MiraItems_1.18.2.jar) |
| **Paper 1.21.11–26.3** | Java 21 baseline; Paper 26.3 requires Java 25 | `ValkyriaItems_1.21.11-26.3.jar` | [Download v0.1.30 JAR](https://github.com/FiveSOCE/Valkyria-Items/releases/download/valkyria-modern-1.21.11-26.3/ValkyriaItems_1.21.11-26.3.jar) |

**Build status:** v0.1.30 passed compatibility and packaging jobs; the published JAR was downloaded and matched against the build. In-game testing remains outstanding.

**Installation:** Back up plugin data, remove older JAR copies and install only the build matching your server. Never install both builds together.

[Legacy source](https://github.com/FiveSOCE/Valkyria-Items/tree/compat/1.18.2) · [Modern source](https://github.com/FiveSOCE/Valkyria-Items) · [All releases](https://github.com/FiveSOCE/Valkyria-Items/releases)

## Project Valkyria migration

The modern plugin identity is **ValkyriaItems**, with `provides: [MiraItems]` for dependent plugins not yet migrated. Its new Java entrypoint lives under `com.valkyria` while original `com.mira` API classes remain available as a compatibility bridge.

- Missing files are copied from `plugins/MiraItems/` to `plugins/ValkyriaItems/` on first startup; existing destination files are never overwritten and the legacy folder is kept for rollback.
- Old permission and command aliases remain available during migration. Server item metadata and external plugin integrations require staging verification before production deployment.
- Modern release JAR: `ValkyriaItems_1.21.11-26.3.jar`. The CI workflow replaces this README's modern download row with a direct asset link only after independently downloading and verifying the published JAR.
- The original Paper 1.18.2 JAR is a separate legacy build, **not** an internally rebranded Valkyria plugin. Do not run both versions together.

## Dependencies and installation

- **Required:** Matching Paper and Java runtime, plus a matching **MiraCore** JAR.
- **Optional:** MiraEnchantments to prevent protected items from receiving runes; PlaceholderAPI, LuckPerms for rank vouchers, EssentialsX, MiraKits, MiraTags, MiraAirdrops, MiraPinata where installed and version-compatible.
- Back up `plugins/MiraItems/` and remove the older JAR before installing a matching build.

## Commands and permissions

| Command | Permission | Purpose |
| --- | --- | --- |
| `/mi <player> <item-or-reward>` | `miraitems.admin` | Give custom signed weapons or vouchers |
| `/mi applyitem <item>` | `miraitems.admin` | Apply authenticated mechanics to held item without replacing its appearance |
| `/mitem`, `/miraitem`, `/miraitems` | `miraitems.admin` | Command aliases |

| Permission | Default | Purpose |
| --- | --- | --- |
| `miraitems.admin` | OP | Signed item issuance, ability administration and diagnostics |

## Signed Item Identity

Every issued MiraItem receives hidden persistent identity including:

- unique issuance UUID
- MiraItem ID
- owner identity
- issue date
- signed backing metadata

Visible lore can remain clean while MiraItems validates the hidden identity. Materially invalid backing strips the special-item identity/ability. Scarcity is issuance-backed: destroying or losing a limited item does not automatically free another issuance slot.

## Permanent Special Items

### Pyro Axe

- Netherite Axe
- Sharpness V / Fire Aspect II
- consecutive damaging hits on the same target scale through 1x → 1.5x → 2x damage
- combo capped at 2x; switching targets starts a new combo
- retaliation from the tracked opponent resets the combo; other players do not reset it
- combos expire after 30 seconds without a qualifying hit
- action bar displays combo stacks and multiplier
- original Wither break-block and anvil landing sounds play at the target from the second confirmed hit onwards; keys, volume and pitch are configurable

### Excalibur

- Golden Sword
- Sharpness X / Infinity X
- maximum issuance: 2
- successful hits blind and slow the target for 3 seconds
- 30-second ability cooldown per issued sword

### Lochaber Axe

- Diamond Axe
- Sharpness X
- maximum issuance: 5
- applies Mining Fatigue I while held
- pulls player targets with a configurable 15% chance, 15-second cooldown, 5-block range and chain particles

### Empower!

- Yearn Goat Horn
- Unbreaking X
- maximum issuance: 10
- grants Resistance II, Speed II and Regeneration II for 30 seconds
- 5-minute cooldown per issued horn

## Vanilla item appearance (v0.1.30)

By default, new items use their vanilla materials; an administrator may configure an issuance template as described below. ValkyriaItems does not assign, enforce, remove or migrate item or armour models. Names, lore, enchantments, abilities, authentication and set bonuses remain intact. Existing items retain their metadata; use newly issued items for a clean test.

## Dynamic Vouchers

MiraItems can generate signed vouchers from live server configuration instead of requiring every reward to be hard-coded.

Supported families include:

- LuckPerms rank vouchers
- MiraTags ownership/permission vouchers
- Jelly Legs
- Home Upgrade I/II/III
- one-use/temporary kit vouchers
- Permanent Fly
- Airdrop Call
- Pinata Call
- Fix Hand permission
- Fix All permission

Rank progression prefers LuckPerms track order, then explicit group weights, then exact-rank ownership when no reliable ladder exists. Staff-style and `miratag_*` backing groups are excluded from rank-voucher generation.

Voucher grants are persisted and verified before consumption where the integration supports it.

## Canonical `/mi` Issuance

`/mi` is the primary staff/console/Tebex issuance command.

Examples:

```text
/mi <player> pyro_axe
/mi <player> Excalibur
/mi <player> Rank.Hermes
/mi <player> Tag.Reaper
/mi <player> Kit.Starter
/mi <player> airdrop
```

Short friendly names hide internal `voucher_` IDs. Dotted store forms remain available when explicit disambiguation is useful.

Player senders require `miraitems.admin`; console remains supported for automation/Tebex.

Legacy `/mitem`, `/miraitem` and `/miraitems` aliases remain available.

## Apply Mechanics to an Existing Item — v0.1.28

Administrators can apply a MiraItem mechanics/ability layer to the single item currently held in the main hand:

```text
/mi applyitem <item>
```

This preserves the held item's:

- material
- display name
- lore
- enchantments
- unrelated metadata

The mechanics overlay remains authenticated, signed and issuance-backed, participates in normal MiraItems cooldown/ability logic, and deliberately does **not** modify the customized carrier item's visuals.

## Custom issuance templates

Use a Nexo or MythicArmors item as the template for future signed ability items without a hard dependency on either plugin.

```text
/mi item override pyroaxe
/mi give FiveS_OCE pyroaxe
/mi item preview pyroaxe
/mi item list
/mi item reset pyroaxe
```

Hold one matching, non-stackable base-material item when saving an override. Applying mechanics beforehand is optional; an already signed carrier must be valid and match the selected definition. Templates preserve the supplied material, visual/equipment components and unrelated third-party metadata. Issued items use the canonical ValkyriaItems name, lore (including the new owner/date), vanilla enchantments and ability; custom enchantment backing from the template is removed. The standalone applyitem command remains effects-only. Existing overrides do not need to be saved again. Previously issued items remain unchanged. Each new issuance receives fresh backing and consumes the normal issuance allowance. Vouchers and containers are excluded. Resetting a template does not reset issuance records or modify existing copies.

Templates persist in `plugins/ValkyriaItems/item-overrides.yml` as serialized item bytes. Back up this file alongside the plugin data. Preview is non-issuing and shows item details in chat. Seasonal-reset preservation has not been separately verified.

## Kit Voucher Delivery

Modern MiraKits integrations use the direct voucher-delivery path so redeemed kit contents appear immediately in the player's inventory. Older MiraKits builds retain the existing console-command fallback.

## Commands

All administration commands require `miraitems.admin`.

| Command | Purpose |
| --- | --- |
| `/mi <player> <item/reward>` | Issues a signed MiraItem or voucher. |
| `/mi applyitem <item>` | Applies authenticated MiraItem mechanics to the held item while preserving its presentation. |
| `/mi item override <item>` | Saves the held item as an issuance template. |
| `/mi item reset <item>` | Restores the default template without clearing issuance records. |
| `/mi item preview <item>` | Inspects the template without issuing an item. |
| `/mi item list` | Lists supported templates and override status. |
| `/mitem give <item>` | Gives the executing player a newly issued item. |
| `/mitem give <player> <item>` | Issues to another player. |
| `/mitem token <repair|rename> <player> [amount]` | Gives supported signed utility tokens. |
| `/mitem inspect` | Inspects held-item identity/backing without modifying it. |
| `/mitem verify` | Performs a non-destructive integrity check. |
| `/mitem migrate` | Refreshes canonical metadata/signature on an already-valid backed item. |
| `/mitem enable <item>` / `/mitem disable <item>` | Controls active availability. |
| `/mitem check <item>` | Shows scarcity/issuance information. |
| `/mitem addlimit <item>` / `/mitem removelimit <item>` | Adjusts issuance capacity. |
| `/mitem reset <item>` | Deliberately resets that item's issuance ledger. |
| `/mitem status` | Shows registry/runtime state. |
| `/mitem test` | Runs diagnostics. |

## API / Integration

`MiraItemsApi` is registered through MiraCore. Other Mira modules can register normal/event items and attach named runtime ability handlers. Built-in ability IDs are reserved so third-party handlers cannot silently replace first-party mechanics.

Event item definitions can include an event ID plus absolute start/end timestamps. Expired definitions are removed from active use without turning admin verification into a destructive operation.

## PlaceholderAPI

Player-context placeholders include:

```text
%miraitems_held_id%
%miraitems_held_ability%
%miraitems_held_cooldown%
%miraitems_held_event%
%miraitems_held_event_remaining%
```

## Custom Tag Voucher
Issue with `/mi <player> CustomTag` (internal ID `voucher_custom_tag`). Requires matching ValkyriaTags. Right-click to open the creator; the original signed voucher remains until the custom tag definition and direct permission have been saved. Successful redemption invalidates the issue ID and consumes the physical item. Personal tags are excluded from ordinary tag voucher discovery. Preserve Items state.yml and Tags tags.yml across seasons.
