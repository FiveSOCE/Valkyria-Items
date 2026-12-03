# External armour visuals (v0.1.29)

ValkyriaItems no longer configures MythicArmors or assigns equipment models. Create and obtain the desired armour using your external visual plugin, then apply the appropriate Dark Rider ability to each held piece with /mi applyitem dark_rider_helmet (or chestplate, leggings, boots). Test the full set and authentication in-game. No direct integration is required or provided.

Existing canonical items migrate exact old configured visual keys during integrity scans. Retain the former mythic-armors configuration until affected items have been migrated; it is only read to identify legacy assignments. New installations do not generate that configuration.
