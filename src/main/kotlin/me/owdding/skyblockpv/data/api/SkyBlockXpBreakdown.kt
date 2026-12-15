package me.owdding.skyblockpv.data.api

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import me.owdding.skyblockpv.api.CollectionAPI
import me.owdding.skyblockpv.api.SkillAPI
import me.owdding.skyblockpv.api.SkillAPI.getSkillLevel
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.data.api.skills.SkillTree
import me.owdding.skyblockpv.data.api.skills.farming.ComposterUpgrade
import me.owdding.skyblockpv.data.api.skills.farming.GardenProfile
import me.owdding.skyblockpv.data.museum.MuseumData
import me.owdding.skyblockpv.data.repo.BestiaryCodecs
import me.owdding.skyblockpv.data.repo.BestiaryCodecs.tiers
import me.owdding.skyblockpv.data.repo.CatacombsCodecs
import me.owdding.skyblockpv.data.repo.CfCodecs
import me.owdding.skyblockpv.data.repo.CorpseMilestoneData
import me.owdding.skyblockpv.data.repo.EssenceData
import me.owdding.skyblockpv.data.repo.GardenUpgrades
import me.owdding.skyblockpv.data.repo.SlayerCodecs
import me.owdding.skyblockpv.data.repo.StaticGardenData
import me.owdding.skyblockpv.utils.Utils
import me.owdding.skyblockpv.utils.json.getPathAs
import tech.thatgravyboat.repolib.api.RepoAPI
import tech.thatgravyboat.skyblockapi.api.data.SkyBlockRarity
import kotlin.math.sqrt
import me.owdding.skyblockpv.data.repo.AttributesData as AttributeLevels

/** One line of the breakdown. A null [xp] means the API has nothing to calculate it from; [missing] says why. */
class XpTask(val name: String, val max: Int, val xp: Int?, val missing: String = "NOT DETECTABLE!", val detectable: Boolean = true)

/** A titled part of a category; only Skill Related Task has more than one. */
class XpGroup(val name: String, val tasks: List<XpTask>) {
    val xp: Int = tasks.sumOf { it.xp ?: 0 }

    /** Without the tasks that can never be detected, so finishing all the others reads as 100%. */
    val max: Int = tasks.filter { it.detectable }.sumOf { it.max }
}

class XpCategory(val type: Type, val groups: List<XpGroup>) {
    val xp: Int = groups.sumOf { it.xp }
    val max: Int = groups.sumOf { it.max }

    /** The bars of NEU's level page, plus Consumables, which Hypixel split off since. */
    enum class Type { CORE, DUNGEON, SLAYING, SKILL, ESSENCE, MISC, STORY, EVENT, CONSUMABLES }
}

/** Garden and Museum come from requests of their own, so they can be missing while the rest is already known. */
sealed interface XpSource<out T> {
    data object Loading : XpSource<Nothing>
    data object Failed : XpSource<Nothing>
    data class Loaded<T>(val value: T) : XpSource<T>
}

/**
 * Where a profile's SkyBlock XP comes from: the tasks of NEU's `LevelPage`, with the ones Hypixel added since and the
 * maximums the in-game SkyBlock Guide shows today.
 *
 * `leveling.completed_tasks` is Hypixel's own record of one-off tasks and is used for every task that is in it; the
 * rest is recalculated from the profile.
 */
class SkyBlockXpBreakdown private constructor(categories: List<XpCategory>) {

    private val categories = categories.associateBy { it.type }

    val tracked: Int = categories.sumOf { it.xp }

    /** Every SkyBlock XP there is, detectable or not. */
    val max: Int = categories.sumOf { category -> category.groups.sumOf { group -> group.tasks.sumOf { it.max } } }

    operator fun get(type: XpCategory.Type): XpCategory = categories.getValue(type)

    companion object {
        fun calculate(profile: SkyBlockProfile, garden: XpSource<GardenProfile>, museum: XpSource<MuseumData>) =
            SkyBlockXpBreakdown(XpCalculator(profile, garden, museum).categories())
    }
}

private class XpCalculator(
    private val profile: SkyBlockProfile,
    private val garden: XpSource<GardenProfile>,
    private val museum: XpSource<MuseumData>,
) {
    private val member = profile.member
    private val completed: Set<String> = strings("leveling.completed_tasks").toSet()
    private val tutorial: Set<String> = strings("objectives.tutorial").toSet()

    fun categories() = listOf(
        category(XpCategory.Type.CORE, core()),
        category(XpCategory.Type.DUNGEON, dungeons()),
        category(XpCategory.Type.SLAYING, slaying()),
        XpCategory(
            XpCategory.Type.SKILL,
            listOf(XpGroup("Mining", mining()), XpGroup("Farming", farming()), XpGroup("Fishing", fishing()), XpGroup("Foraging", foraging())),
        ),
        category(XpCategory.Type.ESSENCE, essenceShops()),
        category(XpCategory.Type.MISC, misc()),
        category(XpCategory.Type.STORY, story()),
        category(XpCategory.Type.EVENT, events()),
        category(XpCategory.Type.CONSUMABLES, consumables()),
    )

    // region helpers

    private fun category(type: XpCategory.Type, tasks: List<XpTask>) = XpCategory(type, listOf(XpGroup("", tasks)))

    private fun task(name: String, max: Int, xp: Int) = XpTask(name, max, xp.coerceIn(0, max))

    private fun unknown(name: String, max: Int) = XpTask(name, max, null, detectable = false)

    private fun <T : Any> task(name: String, max: Int, source: XpSource<T>, xp: (T) -> Int) = when (source) {
        XpSource.Loading -> XpTask(name, max, null, "LOADING...")
        XpSource.Failed -> XpTask(name, max, null, "NO API DATA!")
        is XpSource.Loaded -> task(name, max, xp(source.value))
    }

    private fun long(path: String): Long = member.getPathAs<Long>(path, 0L)
    private fun int(path: String): Int = long(path).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

    private fun strings(path: String): List<String> = member.getPathAs<JsonArray>(path)
        ?.filterIsInstance<JsonPrimitive>()
        ?.map { it.asString }
        ?.filter { it.isNotBlank() }
        .orEmpty()

    /** XP of the completed tasks named [prefix] + a key of [xp]. */
    private fun completed(prefix: String, xp: Map<String, Int>) = xp.entries.sumOf { (id, value) -> if (prefix + id in completed) value else 0 }

    private fun completedCount(prefix: String) = completed.count { it.startsWith(prefix) }

    /** The "3" of `WINTER_ICY_HOOK_3`. */
    private fun String.tier() = substringAfterLast('_').toIntOrNull() ?: 0

    /** The XP of the first [level] levels, when this is the XP of each. */
    private fun List<Int>.upTo(level: Int) = take(level.coerceAtLeast(0)).sum()

    /** How many of these amounts [amount] reaches. */
    private fun List<Int>.reached(amount: Long) = count { it <= amount }

    private fun List<Int>.cumulative() = runningFold(0, Int::plus).drop(1)

    // endregion

    private fun core() = listOf(
        task("Skill Level Up", 8710, skillLevels()),
        task("Museum Donations", 3698, museum, ::museumDonations),
        task("Fairy Souls", 590, int("fairy_soul.fairy_exchanges") * 10),
        task("Accessory Bag", 2304, int("accessory_bag_storage.highest_magical_power")),
        task("Pet Score", 1575, int("leveling.highest_pet_score") * 3),
        task("Collections", 3168, collectionTiers() * 4),
        task("Craft Minions", 3443, minions()),
        task("Bank Upgrades", 200, completed("BANK_UPGRADE_", BANK_XP)),
        task("Fast Travels Unlocked", 405, completedCount("FAST_TRAVEL_") * 15),
    )

    /** 5 XP a level up to 10, 10 up to 25, 20 up to 50 and 30 up to 60. Runecrafting and Social give none. */
    private fun skillLevels() = SkillAPI.skills.filterNot { it.id == "RUNECRAFTING" || it.id == "SOCIAL" }.sumOf { skill ->
        val level = getSkillLevel(skill, profile.skill[skill.skillApiId] ?: 0L, profile)
        steps(level, 10 to 5, 25 to 10, 50 to 20, 60 to 30)
    }

    /** The XP of levels 1..[level], where each of [steps] is the last level that gives its XP. */
    private fun steps(level: Int, vararg steps: Pair<Int, Int>): Int {
        var from = 0
        return steps.sumOf { (to, xp) -> ((minOf(level, to) - from).coerceAtLeast(0) * xp).also { from = to } }
    }

    /** Donating an item also counts for the lower tiers it is upgraded from, even when those were never donated. */
    private fun museumDonations(data: MuseumData): Int {
        val donated = mutableSetOf<String>()
        data.items.forEach { entry ->
            var id: String? = museumMappedIds[entry.id] ?: entry.id
            while (id != null && donated.add(id)) id = museumLowerTiers[id]
        }
        return donated.sumOf { museumXp[it] ?: 0 }
    }

    private fun collectionTiers(): Int {
        val amounts = profile.collections.orEmpty().associate { it.itemId to it.amount }
        return CollectionAPI.collectionData.values.sumOf { category ->
            category.items.entries.sumOf { (id, entry) -> entry.tiers.values.count { it <= (amounts[id] ?: 0L) } }
        }
    }

    /** Tiers I to VI give 1 XP each. */
    private fun minions() = profile.minions.orEmpty().distinct().sumOf { minion ->
        val tier = minion.tier()
        if (tier in 1..6) 1 else MINION_XP.getOrElse(tier - 7) { 0 }
    }

    private fun events(): List<XpTask> {
        val rabbits = CfCodecs.data.rabbits
        val rareRabbits = rabbits[SkyBlockRarity.MYTHIC].orEmpty() + rabbits[SkyBlockRarity.DIVINE].orEmpty()
        val prestige = (int("events.easter.chocolate_level") - 1).coerceAtLeast(0)
        return listOf(
            task("Mining Fiesta", 200, int("leveling.mining_fiesta_ores_mined") / 5_000),
            task("Fishing Festival", 100, int("leveling.fishing_festival_sharks_killed") / 50),
            unknown("Harvest Feast Seasoning", 100),
            task("Spooky Festival", 225, completed("SPOOKY_FESTIVAL_", SPOOKY_XP)),
            task("Hoppity's Hunt", 285, prestige * 25 + rareRabbits.count { int("events.easter.rabbits.$it") > 0 } * 10),
            task("Jacob's Farming Contest", 130, completedCount("FARMING_CONTEST_") * 10),
            task("Perk Shops", 294, completed.filter { it.substringBeforeLast('_') in EVENT_PERKS }.sumOf { SHOP_XP.getOrElse(it.tier() - 1) { 0 } }),
            task("Year of the Witch", 105, completedCount("YOTW_STEW_") * 5),
        )
    }

    private fun dungeons(): List<XpTask> {
        val data = profile.dungeonData
        fun level(xp: Long?) = CatacombsCodecs.data.experience.count { it <= (xp ?: 0L) }.coerceAtMost(50)
        val floors = (0..7).filter { "COMPLETE_CATACOMBS$it" in completed }
        val masterFloors = (1..7).count { "COMPLETE_MASTER_CATACOMBS$it" in completed }
        return listOf(
            task("Catacombs Level Up", 1220, steps(level(data?.dungeonTypes?.get("catacombs")?.experience), 39 to 20, 50 to 40)),
            task("Class Level Up", 1000, data?.classExperience.orEmpty().values.sumOf { level(it) } * 4),
            task("Complete Dungeons", 540, floors.size * 20 + floors.count { it >= 5 } * 10 + masterFloors * 50),
        )
    }

    private fun essenceShops() = ESSENCE_SHOPS.map { (shop, max) ->
        // The repo lists the Starlyn Sisters' perks under the forest shop, but those aren't bought with essence
        val perks = EssenceData.perks[shop].orEmpty().keys.filterNot { it.startsWith("agatha_") || it.startsWith("miria_") }
        task("${shop.replaceFirstChar { it.uppercase() }} Shop", max, perks.sumOf { SHOP_XP.upTo(profile.essenceUpgrades[it] ?: 0) })
    }

    private fun slaying() = listOf(
        task("Slayer Level Up", 3825, SlayerCodecs.data.values.sumOf { SLAYER_LEVEL_XP.upTo(it.getLevel(profile.slayer[it.id]?.exp ?: 0L)) }),
        task("Boss Collections", 1015, bossCollections()),
        task("Bestiary Progress", 5665, bestiary()),
        task("Mythological Kills", 100, int("player_stats.mythos.kills") / 100),
        unknown("Collect Mob Types", 35),
        task("Slay Dragons", 200, completed("KILL_", DRAGON_XP)),
        task(
            "Defeat Slayers", 1200,
            completed.filter { it.startsWith("DEFEAT_") && "_SLAYER_" in it }.sumOf { DEFEAT_SLAYER_XP[it.substringAfterLast('_')] ?: 0 },
        ),
        task("Defeat Kuudra", 300, completed("KILL_KUUDRA_", KUUDRA_XP)),
        task("Defeat Arachne", 60, completed("KILL_ARACHNE_TIER_", mapOf("1" to 20, "2" to 40))),
    )

    /** A Master Mode run counts twice towards its floor's collection, and a Kuudra run once for every tier up to its own. */
    private fun bossCollections(): Int {
        fun completions(type: String, floor: Int) = profile.dungeonData?.dungeonTypes?.get(type)?.completions?.get("$floor") ?: 0L

        val floors = FLOOR_COLLECTIONS.withIndex().sumOf { (index, tiers) ->
            FLOOR_COLLECTION_XP.upTo(tiers.reached(completions("catacombs", index + 1) + completions("master_catacombs", index + 1) * 2))
        }
        val kuudra = KUUDRA_TIERS.withIndex().sumOf { (index, tier) -> long("nether_island_player_data.kuudra_completed_tiers.$tier") * (index + 1) }
        return floors + KUUDRA_COLLECTION_XP.upTo(KUUDRA_COLLECTION.reached(kuudra))
    }

    /** 1 XP a tier, and 10 XP every 10 milestones, which is every 100 tiers. */
    private fun bestiary(): Int {
        val kills = profile.bestiaryData.associate { it.mobId to it.kills }
        val tiers = BestiaryCodecs.allEntries.sumOf { entry -> entry.tiers.reached(entry.mobs.sumOf { kills[it] ?: 0L }) }
        return tiers + tiers / 100 * 10
    }

    private fun mining(): List<XpTask> {
        val mining = profile.mining
        val powder = MITHRIL_CURVE.xp(mining?.powderMithril?.total) +
            GEMSTONE_CURVE.xp(mining?.powderGemstone?.total) +
            GEMSTONE_CURVE.xp(mining?.powderGlacite?.total)
        val corpseMilestone = profile.glacite?.let(CorpseMilestoneData::getCorpseMilestone) ?: 0
        return listOf(
            task("Heart of the Mountain", 3117, treeTiers(profile.skillTrees?.mining, 10) + powder),
            task(
                "Commission Milestones", 255,
                COMMISSION_XP.withIndex().sumOf { (index, xp) -> if ("commission_milestone_reward_skyblock_xp_tier_${index + 1}" in tutorial) xp else 0 },
            ),
            task("Crystal Nucleus Runs", 200, int("leveling.completions.NUCLEUS_RUNS") * 4),
            task("Core of the Mountain", 1000, CORE_XP.upTo(int("skill_tree.nodes.mining.core_of_the_mountain"))),
            task("Fossil Research", 80, profile.glacite?.fossilsDonated.orEmpty().size * 10),
            task("Frozen Corpse Milestones", 140, (1..corpseMilestone).sum() * 5),
        )
    }

    /** Tier 1 needs no experience, so a tree nobody started reads as tier 1 too; only its missing XP tells them apart. */
    private fun treeTiers(tree: SkillTree?, maxTier: Int) =
        if (tree == null || tree.experience <= 0) 0 else TREE_TIER_XP.upTo(tree.getTreeLevel().coerceAtMost(maxTier))

    private fun farming(): List<XpTask> {
        val misc = StaticGardenData.miscData
        val chips = member.getPathAs<JsonObject>("player_data.garden_chips")?.entrySet().orEmpty()
            .mapNotNull { (_, level) -> (level as? JsonPrimitive)?.takeIf { it.isNumber }?.asInt }
        // Sowdust is only spent on chips, and maxing all ten costs exactly the 250M that count for XP
        val sowdust = chips.sumOf { StaticGardenData.chips.getOrElse(it - 1) { 0 }.toLong() }
        return listOf(
            task("Anita's Shop", 250, (int("jacobs_contest.perks.double_drops") + int("jacobs_contest.perks.farming_level_cap")) * 10),
            task("Garden Level", 140, garden) { (it.getGardenLevel() - 1) * 10 },
            task("Visitors Served", 48, garden) {
                misc.uniqueVisitorsAcceptedMilestone.cumulative().reached(it.commissionData.uniqueVisitorsServed.toLong()) * 3
            },
            task("Offers Accepted", 90, garden) { misc.offersAcceptedMilestones.cumulative().reached(it.commissionData.totalCompleted.toLong()) * 3 },
            task("Crop Upgrades", 117, garden) { data -> data.cropUpgradeLevels.values.sumOf { it.toInt() } },
            task("Crop Milestones", 598, garden) { data ->
                // Each list starts with a 0, for no milestone
                StaticGardenData.cropMilestones.entries.sumOf { (crop, milestones) -> milestones.reached(data.resourcesCollected[crop] ?: 0L) - 1 }
            },
            task("Unlocked Plots", 120, garden) { it.unlockedPlots.size * 5 },
            task("Composter Upgrades", 305, garden) { data ->
                ComposterUpgrade.entries.filterNot { it.fakeUpgrade }
                    .sumOf { steps(data.composterData.upgrades[it] ?: 0, 7 to 1, 13 to 2, 19 to 3, 25 to 4) }
            },
            task("Greenhouse Upgrades", 100, garden) { data -> GardenUpgrades.greenhouseEntries.sumOf { data.gardenUpgrades[it] ?: 0 } * 5 },
            task("Visitor Upgrades", 55, garden) { data -> GardenUpgrades.visitorEntries.sumOf { data.gardenUpgrades[it] ?: 0 } * 5 },
            task("DNA Analysis", 90, tutorial.count { it.startsWith("dna_analysis_rewardskyblock_xp_") } * 15),
            task("Sowdust", 250, (sowdust / 1_000_000).toInt()),
            // Unlocking one, then upgrading it to epic (past level 10) and legendary (past level 15)
            task("Farming Chips", 410, chips.count { it > 0 } + chips.count { it > 10 } * 15 + chips.count { it > 15 } * 25),
        )
    }

    private fun fishing(): List<XpTask> {
        val (frogs, fish) = completed.filter { it.startsWith("TROPHY_") }
            .partition { task -> FROGS.any { task.substringBeforeLast('_').endsWith(it) } }
        return listOf(
            task("Trophy Fish", 1080, fish.sumOf { TROPHY_FISH_XP[it.substringAfterLast('_')] ?: 0 }),
            task("Trophy Frogs", 540, frogs.sumOf { TROPHY_FROG_XP[it.substringAfterLast('_')] ?: 0 }),
            task("Hub Fishing Challenges", 21, completed("HUB_CHALLENGE_", HUB_CHALLENGE_XP)),
            unknown("Ship Parts", 15),
            unknown("Ship Crew", 20),
            unknown("Bayou Challenges", 50),
        )
    }

    private fun foraging(): List<XpTask> {
        val whispers = MITHRIL_CURVE.xp(profile.foragingCore?.forestsWhispers?.total) + DESERT_CURVE.xp(profile.foragingCore?.desertWhispers?.total)
        val gifts = profile.foraging?.treeGifts
        val giftTiers = if (gifts == null) 0 else gifts.figTierClaimed + gifts.mangroveTierClaimed + gifts.helixTierClaimed
        return listOf(
            task("Heart of the Forest", 1965, treeTiers(profile.skillTrees?.foraging, 7) + whispers),
            task("Center of the Forest", 250, CORE_XP.upTo(int("skill_tree.nodes.foraging.center_of_the_forest"))),
            task("Tree Gift Milestones", 84, giftTiers * 4),
            task("Safari Milestones", 220, completed.filter { it.startsWith("SAFARI_MILESTONE_") }.sumOf { it.tier() }),
        )
    }

    private fun misc(): List<XpTask> {
        // The index of the last repaired relay, so 0 is one relay
        val relay = member.getPathAs<Int>("nether_island_player_data.abiphone.operator_chip.repaired_index", -1)
        return listOf(
            task("Timecharms", 800, (member.getPathAs<JsonArray>("rift.gallery.secured_trophies")?.size() ?: 0) * 100),
            task("Unlocking Powers", 375, strings("accessory_bag_storage.unlocked_powers").size * 15),
            task("Upgraded Relays", 45, (relay + 1) * 5),
            task("Taming Cap Increases", 100, profile.tamingLevelPetsDonated.size * 10),
            unknown("Hootie Upgrades", 65),
            unknown("Starlyn Sister Levels", 40),
            unknown("Beacon Tiers", 40),
            task("Attribute Levels", 3250, attributeLevels()),
            task("Fish Family", 45, profile.foraging?.fishFamily.orEmpty().size * 3),
            task("Carrolyn's Exportable Crops", 40, completedCount("CARROLYN_EXPORT_CROP_") * 5),
            task("The Dojo", 425, completed("DOJO_BELT_", DOJO_XP)),
            task("Harp Songs", 236, HARP_SONG_XP.entries.sumOf { (song, xp) -> HARP_STEPS.count { "SONG_${song}_$it" in completed } * xp }),
            task("Abiphone Contacts", 850, completedCount("ABIPHONE_") * 10),
            task("Community Shop", 120, completedCount("UPGRADE_") * 10),
            task("Personal Bank", 110, completed("PERSONAL_BANK_", mapOf("ONE" to 25, "TWO" to 35, "THREE" to 50))),
            task("Mage Reputation", 75, completed("MAGES_", REPUTATION_XP)),
            task("Barbarian Reputation", 75, completed("BARBARIANS_", REPUTATION_XP)),
        )
    }

    private fun attributeLevels(): Int {
        val syphoned = profile.attributeData.data.associate { it.id to it.syphoned }
        return RepoAPI.attributes().attributes().values.sumOf { attribute ->
            val rarity = SkyBlockRarity.entries.find { it.name.equals(attribute.rarity, ignoreCase = true) } ?: return@sumOf 0
            // Each list starts with a 0, for no level
            (AttributeLevels[rarity].reached((syphoned[attribute.id().lowercase()] ?: 0).toLong()) - 1).coerceAtLeast(0)
        }
    }

    private fun story(): List<XpTask> {
        val objectives = member.getPathAs<JsonObject>("objectives")
        return listOf(
            task("Rift Guide", 360, riftGuide.count { objectives.getPathAs<String>("$it.status") == "COMPLETE" } * 3),
            task("Complete Objectives", 202, completedCount("OBJECTIVE_") * 5),
            unknown("Chapters", 670),
        )
    }

    private fun consumables() = listOf(
        task("Metaphysical Serum", 15, int("experimentation.serums_drank") * 5),
        task("Reaper Peppers", 50, int("player_data.reaper_peppers_eaten") * 10),
        task("McGrubber's Burger", 25, int("rift.castle.grubber_stacks") * 5),
        task("Wriggling Larva", 25, int("garden_player_data.larva_consumed") * 5),
        task("Refined Jyrre", 10, int("winter_player_data.refined_jyrre_uses") * 2),
        task("Refined Dark Cacao", 10, int("events.easter.refined_dark_cacao_truffles") * 2),
        unknown("Vial Of Venom", 10),
        unknown("Festering Maggot", 10),
        unknown("Spotlite", 10),
        unknown("4 Dwarven O's", 40),
        unknown("Moby-Duck", 5),
        unknown("Brain Food", 25),
        unknown("Filled Rosewater Flask", 10),
        unknown("Mound of Seagrass", 10),
        // Divine Gift, Bowl Of Fresh Air, Very Moldy Bread, Feast Burger, Hunting Toolkit, Farming Toolkit, Isopod Husk,
        // Bee Saliva and Liquid Tuning: what each gives isn't documented, only what the category leaves for all nine
        unknown("9 Other Items", 72),
    )
}

/** Powder and whispers: 1 XP every [perXp] up to [LINEAR_AMOUNT], then less and less (by [factor]) until [cap]. */
private class CurrencyCurve(val perXp: Int, val factor: Double, val cap: Long) {

    fun xp(amount: Long?): Int {
        val total = (amount ?: 0L).coerceIn(0L, cap)
        val linear = (minOf(total, LINEAR_AMOUNT) / perXp).toInt()
        if (total <= LINEAR_AMOUNT) return linear
        val over = SCALE / cap * (total - LINEAR_AMOUNT)
        return linear + (factor * (sqrt(1 + 8 * sqrt(over + 9)) - 3)).toInt()
    }

    private companion object {
        const val LINEAR_AMOUNT = 600_000L
        const val SCALE = 1_758_267.0
    }
}

/** Mithril Powder and Forest Whispers: at most 620 XP. */
private val MITHRIL_CURVE = CurrencyCurve(2400, 3.75, 12_500_000)

/** Gemstone and Glacite Powder: at most 661 XP each. */
private val GEMSTONE_CURVE = CurrencyCurve(2500, 4.25, 20_000_000)

/** Only the 800 XP maximum of Desert Whispers is known; the way there is assumed to follow the Forest Whispers. */
private val DESERT_CURVE = CurrencyCurve(2400, 5.58, 12_500_000)

/** What every essence and event shop gives for tier 1, 2, 3, ... of a perk. */
private val SHOP_XP = listOf(2, 2, 3, 5, 7, 8, 8, 8, 9, 10)
private val ESSENCE_SHOPS = listOf(
    "dragon" to 185, "ice" to 121, "spider" to 126, "undead" to 128, "wither" to 161, "crimson" to 194,
    "gold" to 188, "diamond" to 226, "forest" to 171, "fossil" to 226, "safari" to 414,
)
private val EVENT_PERKS = mapOf(
    "SPOOKY_FESTIVAL" to listOf("CANDY_SCAVENGER", "SPOOKY_HOOK", "PURPLE_VOGUE", "TRICK_OR_TREAT_ENTHUSIAST"),
    "WINTER" to listOf("ICY_HOOK", "PRESENT_CONNOISSEUR", "PROFESSIONAL_GIFTER", "RED_FAD"),
    "FISHING_FESTIVAL" to listOf("FISHING_PRODIGY", "SHARK_SONAR", "DENTURE_COLLECTOR", "ELASMOBRANCHII_AFFINITY"),
    "NATIONAL_MINING_MONTH" to listOf("REFINED_MIND", "FORTUNATE_FESTIVITY", "POWDER_HOARDER", "TITANIUM_TENACITY"),
    "MYTHOLOGICAL_RITUAL" to listOf("STORIED_STINGER", "DEADLY_GREED", "DIANAS_FAVOR", "ELUSIVE_HUNTER"),
    "HARVEST_FEAST" to listOf("NATURAL_TALENT", "FORTUNATE_FEASTING", "FEAST_CRASHERS", "LEFTOVERS"),
).flatMapTo(mutableSetOf()) { (event, perks) -> perks.map { "${event}_$it" } }

private val BANK_XP = mapOf("GOLD" to 20, "DELUXE" to 25, "SUPER_DELUXE" to 30, "PREMIER" to 35, "LUXURIOUS" to 40, "PALATIAL" to 50)
private val SPOOKY_XP = mapOf("WOOD" to 10, "STONE" to 20, "IRON" to 30, "GOLD" to 40, "DIAMOND" to 50, "EMERALD" to 75)

/** From tier VII. */
private val MINION_XP = listOf(2, 3, 4, 6, 12, 24)

private val SLAYER_LEVEL_XP = listOf(15, 25, 35, 50, 75, 100, 125, 150, 150)
private val DEFEAT_SLAYER_XP = mapOf("ONE" to 25, "TWO" to 25, "THREE" to 50, "FOUR" to 50, "FIVE" to 75)
private val KUUDRA_XP = mapOf("NONE" to 20, "HOT" to 40, "BURNING" to 60, "FIERY" to 80, "INFERNAL" to 100)
private val DRAGON_XP = mapOf(
    "SUPERIOR_DRAGON" to 50, "OLD_DRAGON" to 25, "YOUNG_DRAGON" to 25, "WISE_DRAGON" to 25,
    "PROTECTOR_DRAGON" to 25, "UNSTABLE_DRAGON" to 25, "STRONG_DRAGON" to 25,
)

private val FLOOR_COLLECTIONS = List(3) { listOf(25, 50, 100, 150, 250, 1000) } +
    listOf(listOf(25, 50, 150, 250, 400, 1000)) +
    List(3) { listOf(50, 100, 150, 250, 500, 750, 1000) }
private val FLOOR_COLLECTION_XP = listOf(15, 15, 15, 25, 25, 25, 25)
private val KUUDRA_TIERS = listOf("none", "hot", "burning", "fiery", "infernal")
private val KUUDRA_COLLECTION = listOf(10, 100, 500, 2000, 5000)
private val KUUDRA_COLLECTION_XP = listOf(10, 15, 20, 25, 30)

/** Heart of the Mountain; the Heart of the Forest has the first seven. */
private val TREE_TIER_XP = listOf(35, 45, 60, 75, 90, 110, 130, 180, 210, 240)

/** Core of the Mountain; the Center of the Forest has the first five. */
private val CORE_XP = listOf(25, 35, 50, 65, 75, 100, 125, 150, 175, 200)
private val COMMISSION_XP = listOf(20, 30, 30, 50, 50, 75)

private val TROPHY_FISH_XP = mapOf("BRONZE" to 4, "SILVER" to 8, "GOLD" to 16, "DIAMOND" to 32)
private val TROPHY_FROG_XP = mapOf("BRONZE" to 3, "SILVER" to 6, "GOLD" to 12, "DIAMOND" to 24)
private val FROGS = listOf("FROG", "PUDDLE_JUMPER", "REALITY_HOPPER")

/** Only the 21 XP total is known; assumed to rise with the fishing level each sea creature needs. */
private val HUB_CHALLENGE_XP = mapOf(
    "SEA_WALKER" to 1, "SEA_ARCHER" to 2, "SEA_LEECH" to 3, "GUARDIAN_DEFENDER" to 4, "DEEP_SEA_PROTECTOR" to 5, "WATER_HYDRA" to 6,
)

private val DOJO_XP = mapOf("WHITE" to 20, "YELLOW" to 30, "GREEN" to 50, "BLUE" to 75, "BROWN" to 100, "BLACK" to 150)
private val REPUTATION_XP = mapOf("FRIENDLY" to 5, "TRUSTED" to 10, "HONORED" to 20, "HERO" to 40)

/** The best completion percentages of a song that give XP. */
private val HARP_STEPS = listOf(50, 70, 80, 90)

/** What each of [HARP_STEPS] gives. */
private val HARP_SONG_XP = mapOf(
    "HYMN_JOY" to 1, "FRERE_JACQUES" to 1, "AMAZING_GRACE" to 1, "BRAHMS" to 2, "HAPPY_BIRTHDAY" to 2, "GREENSLEEVES" to 2,
    "JEOPARDY" to 4, "MINUET" to 4, "JOY_WORLD" to 4, "PURE_IMAGINATION" to 7, "VIE_EN_ROSE" to 7,
    "FIRE_AND_FLAMES" to 12, "PACHELBEL" to 12,
)

/** Bundled from the NotEnoughUpdates repo (its `museum.json` and `sblevels.json`). */
private val repoData: JsonObject by lazy { Utils.loadFromRepo<JsonObject>("skyblock_xp") ?: JsonObject() }
private val museumXp: Map<String, Int> by lazy { repoObject("museum_xp").mapValues { it.value.asInt } }
private val museumLowerTiers: Map<String, String> by lazy { repoObject("museum_lower_tiers").mapValues { it.value.asString } }
private val museumMappedIds: Map<String, String> by lazy { repoObject("museum_mapped_ids").mapValues { it.value.asString } }
private val riftGuide: List<String> by lazy { repoData.getPathAs<JsonArray>("rift_guide")?.map { it.asString }.orEmpty() }

private fun repoObject(key: String) = repoData.getPathAs<JsonObject>(key)?.asMap().orEmpty()
