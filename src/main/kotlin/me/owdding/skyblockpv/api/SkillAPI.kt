package me.owdding.skyblockpv.api

import com.google.gson.JsonObject
import me.owdding.skyblockpv.SkyBlockPv
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.data.api.skills.SkillData
import me.owdding.skyblockpv.utils.codecs.DefaultedData
import me.owdding.skyblockpv.utils.codecs.LoadData
import net.minecraft.resources.Identifier
import tech.thatgravyboat.skyblockapi.utils.extentions.asInt
import tech.thatgravyboat.skyblockapi.utils.extentions.asLong
import tech.thatgravyboat.skyblockapi.utils.extentions.asString
import tech.thatgravyboat.skyblockapi.utils.http.Http

private const val API_URL = "https://api.hypixel.net/v2/resources/skyblock/skills"

/** The last level in Hypixel's XP table; overflow levels above it follow a formula. */
private const val OVERFLOW_START = 60

object SkillAPI {
    var skills: List<Skill> = emptyList()
        private set

    fun getProgressToNextLevel(skill: Skill, exp: Long, profile: SkyBlockProfile): Float {
        val currentLevel = getSkillLevel(skill, exp, profile)
        if (currentLevel == skill.data.maxLevel) return 1f

        val currentLevelExp = getExpRequired(skill, currentLevel) ?: return 0f
        val actualXp = exp - currentLevelExp
        val requiredForNext = getExpRequired(skill, (currentLevel + 1).coerceAtMost(skill.maxLevel(profile))) ?: return 1f

        return actualXp.toFloat() / (requiredForNext - currentLevelExp)
    }

    fun getExpRequired(skill: Skill, level: Int) = skill.data.skillLevels[level]

    fun getSkillLevel(skill: Skill, exp: Long, profile: SkyBlockProfile): Int {
        val maxLevel = skill.maxLevel(profile)
        return skill.data.skillLevels.entries.lastOrNull { it.value < exp }?.key?.coerceAtMost(maxLevel) ?: 0
    }

    /** Levels past a skill's cap: [currentXp] of the [xpForNext] needed for [level] + 1, and [overflowXp] since the cap. */
    data class Overflow(val level: Int, val currentXp: Long, val xpForNext: Long, val overflowXp: Long)

    /**
     * The overflow level of a maxed [skill], calculated like SkyHanni's `SkillUtil.calculateSkillLevel`: up to level 60
     * with the XP table the skills share, then 7.6M XP for level 61, growing by 600k a level, a step that doubles every
     * ten levels. Null below the cap, and for Runecrafting and Social, whose XP tables are their own.
     */
    fun getOverflow(skill: Skill, exp: Long, profile: SkyBlockProfile): Overflow? {
        val cap = skill.maxLevel(profile)
        val capXp = getExpRequired(skill, cap) ?: return null
        if (getSkillLevel(skill, exp, profile) < cap) return null

        val table = skills.find { it.id == Skills.MINING.id }?.data?.skillLevels ?: return null
        val tableXp = table[OVERFLOW_START] ?: return null
        if (skill.data.skillLevels.any { (level, xp) -> table[level] != xp }) return null

        if (exp < tableXp) {
            val level = (cap until OVERFLOW_START).last { exp >= (table[it] ?: return null) }
            val levelXp = table[level] ?: return null
            val nextXp = table[level + 1] ?: return null
            return Overflow(level, exp - levelXp, nextXp - levelXp, exp - capXp)
        }

        var level = OVERFLOW_START
        var current = exp - tableXp
        var step = 600_000L
        var next = 7_000_000L + step
        while (current >= next) {
            current -= next
            level++
            next += step
            if (level % 10 == 0) step *= 2
        }
        return Overflow(level, current, next, exp - capXp)
    }

    fun getSkill(name: String): Skill {
        return this.skills.find { it.id.equals(name, true) || it.skillApiId.equals(name, true) } ?: UnknownSkill.empty(name)
    }

    interface Skill {
        val data: SkillData
        val id: String
        val icon: Identifier
        fun maxLevel(profile: SkyBlockProfile): Int = data.maxLevel
        fun hasFloatingLevelCap(): Boolean = false
        val skillApiId get() = "SKILL_$id"
    }

    enum class Skills : Skill {
        COMBAT,
        FISHING,
        MINING,
        FORAGING {
            override fun hasFloatingLevelCap() = true
            override fun maxLevel(profile: SkyBlockProfile): Int {
                var base = 50
                base += profile.foraging?.foragingLevelCap ?: 0
                if (CollectionAPI.hasCollectionTier(profile, "FIG_LOG", 9)) base++
                if (CollectionAPI.hasCollectionTier(profile, "MANGROVE_LOG", 9)) base++
                if (CollectionAPI.hasCollectionTier(profile, "HELIX_LOG", 9)) base++
                return base
            }
        },
        ENCHANTING,
        ALCHEMY,
        HUNTING,
        SOCIAL,
        RUNECRAFTING,
        CARPENTRY,
        FARMING {
            override fun hasFloatingLevelCap() = true
            override fun maxLevel(profile: SkyBlockProfile) = profile.farmingData.perks.farmingLevelCap + 50
        },
        TAMING {
            override fun hasFloatingLevelCap() = true
            override fun maxLevel(profile: SkyBlockProfile) = profile.tamingLevelPetsDonated.size + 50
        };

        private var internalSkillData: SkillData? = null
        override val data: SkillData
            get() = internalSkillData ?: throw UnsupportedOperationException("Internal skill data is not yet supported")
        override val id: String = name
        override val icon: Identifier by lazy { SkyBlockPv.id("icon/skill/${id.lowercase()}") }

        @LoadData
        companion object : DefaultedData {
            override suspend fun load() {
                val skills = get()?.getAsJsonObject("skills") ?: return
                SkillAPI.skills = skills.entrySet().map { (key, value) ->
                    val skillData = value.asJsonObject.toSkillData()

                    runCatching {
                        Skills.valueOf(key).also { skill -> skill.internalSkillData = skillData }
                    }.getOrElse {
                        UnknownSkill(key, skillData)
                    }
                }
            }
        }
    }

    data class UnknownSkill(override val id: String, override val data: SkillData) : Skill {
        override val icon: Identifier = QUESTIONMARK

        companion object {
            val QUESTIONMARK: Identifier = SkyBlockPv.id("icon/questionmark")
            fun empty(name: String) = UnknownSkill(name, SkillData(name, 0, emptyMap()))
        }
    }

    private fun JsonObject.toSkillData() = SkillData(
        name = this["name"].asString(""),
        maxLevel = this["maxLevel"].asInt(0),
        skillLevels = this.getAsJsonArray("levels").associate { it.asJsonObject.let { it["level"].asInt(0) to it["totalExpRequired"].asLong(0) } },
    )

    private suspend fun get(): JsonObject? = Http.getResult<JsonObject>(url = API_URL).getOrNull()
}
