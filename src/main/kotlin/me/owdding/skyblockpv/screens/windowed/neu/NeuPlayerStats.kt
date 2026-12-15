package me.owdding.skyblockpv.screens.windowed.neu

import me.owdding.skyblockpv.api.SkillAPI
import me.owdding.skyblockpv.api.SkillAPI.getSkillLevel
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import net.minecraft.world.item.ItemStack
import tech.thatgravyboat.skyblockapi.utils.extentions.getRawLore
import tech.thatgravyboat.skyblockapi.utils.extentions.getSkyBlockId
import tech.thatgravyboat.skyblockapi.utils.text.TextColor

/**
 * The player stats older NEU versions showed on the main page (`PlayerStats.getStats`). No page shows them right now:
 * the SkyBlock Level display took their place, as it did in NEU. They are made of base stats, plus passive bonuses
 * (skill rewards, fairy soul exchanges, HotM), plus the stats in the lore of the worn armour, equipment and accessories.
 * NEU reads its base stats and skill rewards from its repo; SkyBlockPV has no such table, so the current
 * Hypixel values are written out below. Pet, set-bonus and slayer stats are not counted.
 */
object NeuPlayerStats {

    enum class Stat(val label: String, val color: Int, val base: Double, val lore: String?) {
        HEALTH("❤ Health", TextColor.RED, 100.0, "Health"),
        DEFENCE("❈ Defence", TextColor.GREEN, 0.0, "Defense"),
        STRENGTH("❁ Strength", TextColor.RED, 0.0, "Strength"),
        SPEED("✦ Speed", TextColor.WHITE, 100.0, "Speed"),
        CRIT_CHANCE("☣ Crit Chance", TextColor.BLUE, 30.0, "Crit Chance"),
        CRIT_DAMAGE("☠ Crit Damage", TextColor.BLUE, 50.0, "Crit Damage"),
        ATTACK_SPEED("⚔ Attack Speed", TextColor.YELLOW, 0.0, "Bonus Attack Speed"),
        INTELLIGENCE("✎ Intelligence", TextColor.AQUA, 0.0, "Intelligence"),
        SEA_CREATURE_CHANCE("α SC Chance", TextColor.DARK_AQUA, 20.0, "Sea Creature Chance"),
        MAGIC_FIND("✯ Magic Find", TextColor.AQUA, 0.0, "Magic Find"),
        // Hypixel renamed Pet Luck to Pet Growth (Taming still gives +1 a level). Its new symbol is a glyph from Hypixel's
        // resource pack, so this keeps Pet Luck's ♣
        PET_GROWTH("♣ Pet Growth", TextColor.LIGHT_PURPLE, 0.0, "Pet Growth"),
        FEROCITY("⫽ Ferocity", TextColor.RED, 0.0, "Ferocity"),
        ABILITY_DAMAGE("✹ Ability Damage", TextColor.RED, 0.0, "Ability Damage"),
        MINING_FORTUNE("☘ Mining Fortune", TextColor.GOLD, 0.0, "Mining Fortune"),
        MINING_SPEED("⸕ Mining Speed", TextColor.GOLD, 0.0, "Mining Speed"),
        ;

        val pattern: Regex? = lore?.let { Regex("^${Regex.escape(it)}: ([+-][0-9,.]+)") }

        /** NEU splits "❤ Health" into the symbol and the name for its tooltip lines. */
        val symbol: String get() = label.substringBefore(' ')
        val statName: String get() = label.substringAfter(' ')
    }

    class Breakdown(val base: Double, val passive: Double, val items: Double) {
        val total: Double get() = base + passive + items
    }

    fun calculate(profile: SkyBlockProfile): Map<Stat, Breakdown> {
        val passive = passiveBonuses(profile)
        val items = itemBonuses(profile)
        return Stat.entries.associateWith { Breakdown(it.base, passive[it] ?: 0.0, items[it] ?: 0.0) }
    }

    private fun passiveBonuses(profile: SkyBlockProfile): Map<Stat, Double> {
        val bonus = mutableMapOf<Stat, Double>()
        fun add(stat: Stat, amount: Double) {
            bonus[stat] = (bonus[stat] ?: 0.0) + amount
        }

        fun level(id: String): Int {
            val exp = profile.skill["SKILL_$id"] ?: return 0
            return getSkillLevel(SkillAPI.getSkill(id), exp, profile)
        }

        /** Sums a per-level reward that steps up at the given levels, e.g. 1-14: +1, 15+: +2. */
        fun stepped(level: Int, vararg steps: Pair<Int, Double>): Double = (1..level).sumOf { lvl ->
            steps.last { lvl >= it.first }.second
        }

        // Skill rewards
        add(Stat.HEALTH, stepped(level("FARMING"), 1 to 2.0, 15 to 3.0, 20 to 4.0, 26 to 5.0))
        add(Stat.HEALTH, stepped(level("FISHING"), 1 to 2.0, 15 to 3.0, 20 to 4.0, 26 to 5.0))
        add(Stat.HEALTH, level("CARPENTRY").toDouble())
        add(Stat.DEFENCE, stepped(level("MINING"), 1 to 1.0, 15 to 2.0))
        add(Stat.STRENGTH, stepped(level("FORAGING"), 1 to 1.0, 15 to 2.0))
        add(Stat.CRIT_CHANCE, level("COMBAT") * 0.5)
        add(Stat.INTELLIGENCE, stepped(level("ENCHANTING"), 1 to 1.0, 15 to 2.0))
        add(Stat.INTELLIGENCE, stepped(level("ALCHEMY"), 1 to 1.0, 15 to 2.0))
        add(Stat.ABILITY_DAMAGE, level("ENCHANTING") * 0.5)
        add(Stat.PET_GROWTH, level("TAMING").toDouble())
        add(Stat.MINING_FORTUNE, level("MINING") * 4.0)

        // Fairy soul exchanges, five souls each (NEU's getFairyBonus)
        val exchanges = profile.fairySouls / 5
        add(Stat.SPEED, (exchanges / 10).toDouble())
        for (i in 0 until exchanges) {
            val extra = if ((i + 1) % 5 == 0) 2.0 else 1.0
            add(Stat.STRENGTH, extra)
            add(Stat.DEFENCE, extra)
            add(Stat.HEALTH, 3.0 + i / 2)
        }

        // HotM mining speed and fortune nodes (NEU's getHOTMBonuses)
        profile.skillTrees?.selectedMining?.nodes?.let { nodes ->
            add(Stat.MINING_SPEED, (nodes["mining_speed"] ?: 0) * 20.0 + (nodes["mining_speed_2"] ?: 0) * 40.0)
            add(Stat.MINING_FORTUNE, (nodes["mining_fortune"] ?: 0) * 5.0 + (nodes["mining_fortune_2"] ?: 0) * 5.0)
        }
        return bonus
    }

    /** Stats from the lore of the worn armour and equipment, and every accessory once (NEU's getItemBonuses). */
    private fun itemBonuses(profile: SkyBlockProfile): Map<Stat, Double> {
        val inventory = profile.inventory ?: return emptyMap()
        val worn = inventory.armorItems.orEmpty() + inventory.equipmentItems.orEmpty()
        val accessories = inventory.talismans.orEmpty().flatten()
            .filterNot { it.isEmpty }
            .distinctBy { it.getSkyBlockId() ?: it.hoverName.string }

        val bonus = mutableMapOf<Stat, Double>()
        (worn + accessories).filterNot(ItemStack::isEmpty).forEach { stack ->
            stack.getRawLore().forEach { line ->
                Stat.entries.forEach { stat ->
                    val value = stat.pattern?.find(line.trim())?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
                    if (value != null) bonus[stat] = (bonus[stat] ?: 0.0) + value
                }
            }
        }
        return bonus
    }
}
