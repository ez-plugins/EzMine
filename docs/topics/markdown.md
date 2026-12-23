EzMine rewards your miners with ranked ore drops, instant smelting, XP boosts and special pickaxes. It builds on vanilla mining, so there are no custom blocks and no resource pack is required.

## Mining ranks

Give ranks their own drop and XP multipliers, auto-smelt and fortune rules through permissions, skill levels or LuckPerms groups. Here an Elite miner gets two diamonds from one ore.

![Mining ranks](https://raw.githubusercontent.com/ez-plugins/EzMine/main/docs/topics/media/ranks.gif)

## 3x3 area mining

Clear nine blocks with one swing. Sneak and right-click to switch between flat and upright.

![3x3 area mining](https://raw.githubusercontent.com/ez-plugins/EzMine/main/docs/topics/media/area-mining.gif)

## Vein miner

Break one ore and the whole connected vein comes with it (limit configurable).

![Vein miner](https://raw.githubusercontent.com/ez-plugins/EzMine/main/docs/topics/media/vein-miner.gif)

## Auto-smelt

Ores drop as ingots, straight from the block.

![Auto-smelt](https://raw.githubusercontent.com/ez-plugins/EzMine/main/docs/topics/media/auto-smelt.gif)

## Ore searcher

Every block you mine shows short hints pointing at ores nearby.

![Ore searcher](https://raw.githubusercontent.com/ez-plugins/EzMine/main/docs/topics/media/ore-searcher.gif)

## Pickaxe shop

Players open `/pickaxe` to see what every tool does and claim it for free or buy it through Vault. Paid tools ask for confirmation, and prices a player cannot afford show in red.

![Pickaxe shop](https://raw.githubusercontent.com/ez-plugins/EzMine/main/docs/topics/media/pickaxe-shop.gif)

## And more

- **Per world and per region**: Use different rank ladders per world or WorldGuard region, or turn EzMine off in some worlds.
- **Tracked blocks**: Limit EzMine to the blocks you choose. By default it manages every block.
- **Block overrides**: Tune single materials per rank, such as double ancient debris.
- **Your own tools**: Combine abilities into new pickaxes in `tools.yml`.

## Install

1. Put the EzMine jar in your `plugins` folder and restart.
2. Give players rank permissions such as `ezmine.rank.vip`.
3. Edit `ranks.yml`, `settings.yml` and `tools.yml`, then run `/ezmine reload`.

Requires Paper, Spigot or Purpur 1.21.x or 26.x, and Java 25 or newer.

## Commands

| Command | What it does | Permission |
| --- | --- | --- |
| `/ezmine` | Show your rank and profile | `ezmine.command` (everyone) |
| `/ezmine reload` | Reload the configuration | `ezmine.reload` (op) |
| `/ezmine tool <id> [player]` | Give a custom tool | `ezmine.custom-tool` (op) |
| `/pickaxe` | Open the pickaxe shop | `ezmine.pickaxe` (everyone) |

## Plugins that pair well with EzMine

- [EzEconomy](https://modrinth.com/plugin/ezeconomy): Vault economy provider for paid tools in the pickaxe shop.
- [EzSkills](https://modrinth.com/plugin/ez-skills): Unlock ranks with mining skill levels and award XP per block.
- [EzShops](https://modrinth.com/plugin/ezshops): Let players sell what they mine in shop menus.
- [EzAuction](https://modrinth.com/plugin/ezauction): A player marketplace with listings and buy orders.
- [EzBoost](https://modrinth.com/plugin/ezboost): Token-based boosters such as speed buffs.

Also works with Vault, mcMMO, WorldGuard and LuckPerms. All optional.

## Help

[Documentation](https://ez-plugins.github.io/EzMine/) · [Discord](https://discord.gg/yWP95XfmBS)
