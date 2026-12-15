package me.owdding.skyblockpv.config

import com.teamresourceful.resourcefulconfigkt.api.CategoryKt
import me.owdding.lib.utils.config.AutoTranslated

object DevConfig : CategoryKt("Dev"), AutoTranslated {

    override val translationBase: String = "skyblockpv.dev"

    var devMode by autoBoolean(false)

    var hoppityParser by autoBoolean(false)

    var sacksParser by autoBoolean(false)

    var offlineMode by autoBoolean(false) {
        condition = { devMode }
    }
}
