package com.duskbrood.sim

import kotlin.math.roundToInt

/** What hero strengths and hero upgrades can change. In [text], # is the amount, % the amount in percent, W the hero's weapon and S their skill. */
enum class Stat(val text: String, val icon: Spr?) {
    DAMAGE("+% damage", Spr.P_FANG), HEALTH("+% max health", Spr.P_HEART), SPEED("+% move speed", Spr.P_BOOTS),
    HASTE("Attack % faster", Spr.P_GLASS), AREA("+% attack size", Spr.P_CANDLE), PICKUP("+% pickup range", Spr.P_LODE),
    CRIT("+% critical chance", Spr.I_SWORDS), ARMOR("Take % less damage", Spr.I_SHIELD), REGEN("Heal # health per second", Spr.MEAT),
    GOLD("+% gold", Spr.P_COIN), XP("+% XP", Spr.I_STAR), VELOCITY("+% projectile speed", Spr.P_FEATHER),
    CRIT_DAMAGE("Critical hits deal +% damage", Spr.I_SWORDS), LEECH("Heal # health per kill", Spr.I_SKULL),
    SLAYER("+% damage to bosses and elites", Spr.I_CROWN), RAGE("+% damage below half health", Spr.P_FANG),
    SPIKES("Foes that hit you take # damage", Spr.P_HEART), DODGE("% chance to dodge a hit", Spr.P_BOOTS),

    // the starting weapon; a null icon means the weapon's own
    W_DAMAGE("W deals +% damage", null), W_HASTE("W attacks % faster", null), W_SIZE("W is % larger", null),
    W_COUNT("W gets +# per attack", null), W_LEVEL("Start with W # level higher", null),

    // the skill
    S_DAMAGE("S deals +% damage", Spr.I_SPARK), S_SIZE("S is % larger", Spr.I_SPARK), S_CD("S recharges % sooner", Spr.I_CLOCK),
    S_TWICE("S goes off twice", Spr.I_SPARK), S_GUARD("S keeps you unharmed for # more seconds", Spr.I_SHIELD),
    S_FREEZE("S freezes foes near you for # seconds", Spr.W_FROST), S_RUSH("Attack 60% faster for # seconds after S", Spr.P_GLASS),
    S_HEAL("S restores % of your health", Spr.MEAT),
}

class Upgrade(val title: String, val stat: Stat, val amount: Float, hero: Hero, val cost: Int) {
    val icon = stat.icon ?: hero.weapon.icon
    val desc = stat.say(amount, hero)
}

/** [Stat.text] with the numbers and names filled in. */
fun Stat.say(amount: Float, hero: Hero) = Regex("(?<!60)%|#|\\b[WS]\\b").replace(text) {
    when (it.value) {
        "%" -> "${(amount * 100).roundToInt()}%"
        "#" -> { val r = (amount * 100).roundToInt() / 100f; if (r % 1f == 0f) "${r.toInt()}" else "$r" }
        "W" -> hero.weapon.title
        else -> hero.skill
    }
}

/** What the [owned] upgrades of this hero add up to for [stat]. */
fun Hero.bonus(owned: Int, stat: Stat): Float { var sum = 0f; for ((i, u) in upgrades.withIndex()) if (owned ushr i and 1 == 1 && u.stat == stat) sum += u.amount; return sum }

/** Gold returned for an upgrade that cost [paid]. A quarter is lost. */
fun refundOf(paid: Int) = paid * 3 / 4

/** What [rank] ranks of this perk add up to. */
fun Perk.at(rank: Int) = Regex("\\d+").replace(desc) { "${it.value.toInt() * rank}" }

private val COST = intArrayOf(40, 90, 180, 320, 550)

/** All 25 in price steps of five: three shared ones, then two of the hero's own. Saves store positions, so never reorder them. */
val Hero.upgrades: List<Upgrade> get() = ALL[ordinal]

/** Position of one that only this hero has. */
fun isOwn(i: Int) = i % 5 >= 3

private typealias Up = Triple<String, Stat, Float>
private fun u(title: String, stat: Stat, amount: Float) = Up(title, stat, amount)

private val SHARED = listOf(
    u("Keen Edge", Stat.DAMAGE, .04f), u("Thick Skin", Stat.HEALTH, .06f), u("Long Reach", Stat.PICKUP, .15f),
    u("Light Step", Stat.SPEED, .03f), u("Quick Hands", Stat.HASTE, .03f), u("Coin Sense", Stat.GOLD, .1f),
    u("Heavy Blows", Stat.DAMAGE, .05f), u("Old Lessons", Stat.XP, .05f), u("Slow Mending", Stat.REGEN, .2f),
    u("Stout Heart", Stat.HEALTH, .08f), u("Sharp Eye", Stat.CRIT, .03f), u("Wide Arc", Stat.AREA, .06f),
    u("Master's Might", Stat.DAMAGE, .06f), u("Master's Pace", Stat.HASTE, .05f), u("Master's Guard", Stat.ARMOR, .06f),
)

private fun own(h: Hero): List<Up> = when (h) {
    Hero.WARDEN -> listOf(
        u("Kindling", Stat.W_DAMAGE, .12f), u("Trimmed Wick", Stat.S_CD, .1f), u("Watchful", Stat.XP, .08f), u("Bright Lens", Stat.S_SIZE, .2f),
        u("Split Ember", Stat.W_COUNT, 1f), u("White Flame", Stat.S_DAMAGE, .3f), u("Stoked", Stat.W_HASTE, .1f), u("Warm Light", Stat.S_HEAL, .1f),
        u("Seasoned", Stat.W_LEVEL, 1f), u("Second Flare", Stat.S_TWICE, 1f))
    Hero.REAPER -> listOf(
        u("Whetstone", Stat.W_DAMAGE, .12f), u("Grim Patience", Stat.HEALTH, .08f), u("Long Blade", Stat.W_SIZE, .12f), u("Rich Harvest", Stat.S_DAMAGE, .3f),
        u("Soul Tithe", Stat.LEECH, .05f), u("Early Harvest", Stat.S_CD, .12f), u("Tireless Arm", Stat.W_HASTE, .12f), u("Wide Harvest", Stat.S_SIZE, .25f),
        u("Death's Door", Stat.RAGE, .25f), u("Second Harvest", Stat.S_TWICE, 1f))
    Hero.WITCH -> listOf(
        u("Bitter Brew", Stat.W_DAMAGE, .12f), u("Night Owl", Stat.S_CD, .1f), u("Big Cauldron", Stat.W_SIZE, .1f), u("Strong Dose", Stat.S_DAMAGE, .3f),
        u("Cruel Mix", Stat.CRIT, .05f), u("Spilled Over", Stat.S_SIZE, .2f), u("Quick Stir", Stat.W_HASTE, .08f), u("Numbing Fumes", Stat.S_FREEZE, 1.5f),
        u("Hex Mastery", Stat.AREA, .06f), u("Long Midnight", Stat.S_TWICE, 1f))
    Hero.STORM -> listOf(
        u("Static", Stat.W_DAMAGE, .12f), u("Tailwind", Stat.SPEED, .04f), u("Gathering Clouds", Stat.S_CD, .12f), u("Fat Bolts", Stat.W_SIZE, .2f),
        u("Forked", Stat.W_COUNT, 1f), u("High Voltage", Stat.S_DAMAGE, .3f), u("Conductor", Stat.CRIT, .06f), u("Overcharge", Stat.S_RUSH, 4f),
        u("Rolling Thunder", Stat.W_HASTE, .15f), u("Eye of the Storm", Stat.S_TWICE, 1f))
    Hero.FROST -> listOf(
        u("Biting Cold", Stat.W_DAMAGE, .12f), u("Ice Skin", Stat.ARMOR, .05f), u("Early Frost", Stat.S_CD, .1f), u("Wide Chill", Stat.W_SIZE, .12f),
        u("Shatter", Stat.S_DAMAGE, .5f), u("Icicles", Stat.SPIKES, 12f), u("Hard Winter", Stat.W_HASTE, .12f), u("Cold Comfort", Stat.S_HEAL, .12f),
        u("Glacier", Stat.HEALTH, .15f), u("Cold Blood", Stat.S_RUSH, 5f))
    Hero.SOUL -> listOf(
        u("Restless", Stat.W_DAMAGE, .12f), u("Grave Goods", Stat.GOLD, .1f), u("Wake the Dead", Stat.S_CD, .1f), u("Cruel Spirits", Stat.CRIT_DAMAGE, .25f),
        u("Extra Mourner", Stat.W_COUNT, 1f), u("Angry Swarm", Stat.S_DAMAGE, .3f), u("Last Breath", Stat.LEECH, .05f), u("Great Spirits", Stat.S_SIZE, .25f),
        u("Endless Wake", Stat.W_HASTE, .15f), u("Second Funeral", Stat.S_TWICE, 1f))
    Hero.STAR -> listOf(
        u("Dense Core", Stat.W_DAMAGE, .12f), u("Star Chart", Stat.XP, .08f), u("Wide Crater", Stat.W_SIZE, .15f), u("Alignment", Stat.S_CD, .12f),
        u("Twin Stars", Stat.W_COUNT, 1f), u("Red Giant", Stat.S_SIZE, .25f), u("Close Orbit", Stat.W_HASTE, .1f), u("Heavy Heavens", Stat.S_DAMAGE, .35f),
        u("Giant Killer", Stat.SLAYER, .25f), u("Second Sky", Stat.S_TWICE, 1f))
    Hero.BONE -> listOf(
        u("Sharp Marrow", Stat.W_DAMAGE, .12f), u("Bone Trade", Stat.GOLD, .12f), u("Hard Shell", Stat.ARMOR, .05f), u("Quick Carving", Stat.S_CD, .1f),
        u("Spare Bones", Stat.W_COUNT, 1f), u("Tall Bastion", Stat.S_DAMAGE, .35f), u("Fast Hands", Stat.W_HASTE, .15f), u("Mended Bones", Stat.S_HEAL, .12f),
        u("Bone Deep", Stat.HEALTH, .15f), u("Long Siege", Stat.S_GUARD, 2f))
    Hero.SUN -> listOf(
        u("Morning Prayer", Stat.REGEN, .3f), u("Bright Halo", Stat.W_DAMAGE, .12f), u("Early Dawn", Stat.S_CD, .1f), u("Wide Halo", Stat.W_SIZE, .1f),
        u("Scorching Light", Stat.S_DAMAGE, .35f), u("Blessed", Stat.HEALTH, .1f), u("High Noon", Stat.W_HASTE, .15f), u("Healing Rays", Stat.S_HEAL, .15f),
        u("Sun Shield", Stat.S_GUARD, 2f), u("Two Suns", Stat.S_TWICE, 1f))
    Hero.RAVEN -> listOf(
        u("Sharp Beaks", Stat.W_DAMAGE, .12f), u("On the Wing", Stat.SPEED, .04f), u("Whistle", Stat.S_CD, .1f), u("Great Ravens", Stat.W_SIZE, .15f),
        u("New Hatchling", Stat.W_COUNT, 1f), u("Hungry Flock", Stat.S_DAMAGE, .3f), u("Shiny Things", Stat.PICKUP, .3f), u("Short Rest", Stat.W_HASTE, .2f),
        u("Featherlight", Stat.DODGE, .08f), u("Second Flock", Stat.S_TWICE, 1f))
    Hero.THORN -> listOf(
        u("Prickly", Stat.SPIKES, 10f), u("Long Thorns", Stat.W_DAMAGE, .12f), u("Deep Roots", Stat.HEALTH, .08f), u("Fast Growth", Stat.S_CD, .1f),
        u("More Thorns", Stat.W_COUNT, 2f), u("Wild Growth", Stat.S_DAMAGE, .3f), u("Spring Sap", Stat.REGEN, .4f), u("Tangled", Stat.S_FREEZE, 1.5f),
        u("Iron Bark", Stat.ARMOR, .08f), u("Full Bloom", Stat.S_TWICE, 1f))
    Hero.MOON -> listOf(
        u("Silver Edge", Stat.W_DAMAGE, .12f), u("Soft Steps", Stat.DODGE, .04f), u("New Moon", Stat.S_CD, .1f), u("Broad Disc", Stat.W_SIZE, .15f),
        u("Paired Discs", Stat.W_COUNT, 1f), u("Harvest Moon", Stat.S_SIZE, .25f), u("Clean Cut", Stat.CRIT, .06f), u("Moonlit Edge", Stat.S_DAMAGE, .35f),
        u("Dance of Blades", Stat.W_HASTE, .15f), u("Blue Moon", Stat.S_TWICE, 1f))
    Hero.PYRE -> listOf(
        u("Hot Coals", Stat.W_DAMAGE, .12f), u("Dry Tinder", Stat.S_CD, .1f), u("Hot Wind", Stat.VELOCITY, .15f), u("Big Flames", Stat.W_SIZE, .2f),
        u("Extra Spark", Stat.W_COUNT, 1f), u("Backdraft", Stat.S_DAMAGE, .4f), u("Burnout", Stat.RAGE, .2f), u("Burning Fast", Stat.S_RUSH, 4f),
        u("Inferno", Stat.S_SIZE, .3f), u("Wildfire", Stat.S_TWICE, 1f))
    Hero.KNIGHT -> listOf(
        u("Notched Blade", Stat.W_DAMAGE, .12f), u("Old Armour", Stat.ARMOR, .05f), u("Spiked Plate", Stat.SPIKES, 14f), u("Oath Renewed", Stat.S_CD, .12f),
        u("Greatsword", Stat.W_SIZE, .12f), u("Heavy Vow", Stat.S_DAMAGE, .4f), u("Unbroken", Stat.HEALTH, .12f), u("Second Wind", Stat.S_HEAL, .12f),
        u("Last Stand", Stat.RAGE, .3f), u("Long Vow", Stat.S_GUARD, 2f))
    Hero.PLAGUE -> listOf(
        u("Foul Mix", Stat.W_DAMAGE, .12f), u("Good Mask", Stat.ARMOR, .04f), u("Quick Spread", Stat.S_CD, .1f), u("Deep Pools", Stat.W_SIZE, .15f),
        u("Full Satchel", Stat.W_COUNT, 1f), u("Virulent", Stat.S_DAMAGE, .35f), u("Leeches", Stat.LEECH, .06f), u("Wide Outbreak", Stat.S_SIZE, .2f),
        u("House Calls", Stat.W_HASTE, .15f), u("Second Wave", Stat.S_TWICE, 1f))
    Hero.TIDE -> listOf(
        u("Cold Water", Stat.W_DAMAGE, .12f), u("Undertow", Stat.PICKUP, .25f), u("High Tide", Stat.S_CD, .12f), u("Wide Swell", Stat.W_SIZE, .1f),
        u("Crushing Wave", Stat.S_DAMAGE, .4f), u("Sea Legs", Stat.SPEED, .05f), u("Quick Tides", Stat.W_HASTE, .12f), u("Icy Depths", Stat.S_FREEZE, 2f),
        u("Drowned Lore", Stat.XP, .1f), u("Second Tide", Stat.S_TWICE, 1f))
    Hero.THIEF -> listOf(
        u("Deep Pockets", Stat.GOLD, .12f), u("Honed Disc", Stat.W_DAMAGE, .12f), u("Nimble", Stat.DODGE, .05f), u("Light Fingers", Stat.S_CD, .12f),
        u("Spare Disc", Stat.W_COUNT, 1f), u("Dirty Trick", Stat.S_DAMAGE, .35f), u("Getaway", Stat.SPEED, .05f), u("Vanish", Stat.S_GUARD, 2f),
        u("Backstab", Stat.CRIT_DAMAGE, .4f), u("Double Take", Stat.S_TWICE, 1f))
    Hero.MONK -> listOf(
        u("Inner Light", Stat.W_DAMAGE, .12f), u("Calm Mind", Stat.S_CD, .1f), u("Empty Hand", Stat.CRIT_DAMAGE, .2f), u("Wide Aura", Stat.W_SIZE, .1f),
        u("Iron Palm", Stat.S_DAMAGE, .35f), u("Flowing Step", Stat.DODGE, .05f), u("Steady Breath", Stat.REGEN, .4f), u("Long Arms", Stat.S_SIZE, .2f),
        u("Focus", Stat.W_HASTE, .15f), u("Thousand Palms", Stat.S_TWICE, 1f))
    Hero.HUNT -> listOf(
        u("Barbed", Stat.W_DAMAGE, .12f), u("Big Game", Stat.SLAYER, .15f), u("Ready Hand", Stat.S_CD, .1f), u("Tracker", Stat.SPEED, .04f),
        u("Full Quiver", Stat.W_COUNT, 2f), u("Boar Spears", Stat.S_DAMAGE, .35f), u("Weak Spot", Stat.CRIT, .06f), u("Thrill of the Hunt", Stat.S_RUSH, 4f),
        u("Trophy Hunter", Stat.SLAYER, .3f), u("Second Volley", Stat.S_TWICE, 1f))
    Hero.VAMP -> listOf(
        u("Thirst", Stat.LEECH, .04f), u("Pale Servants", Stat.W_DAMAGE, .12f), u("Restless Night", Stat.S_CD, .1f), u("Cornered", Stat.RAGE, .15f),
        u("Another Thrall", Stat.W_COUNT, 1f), u("Blood Feast", Stat.S_HEAL, .1f), u("Night Hunter", Stat.W_HASTE, .12f), u("Cruel Rite", Stat.S_DAMAGE, .4f),
        u("Ancient Blood", Stat.HEALTH, .15f), u("Long Night", Stat.S_RUSH, 4f))
}

private val ALL = Hero.entries.map { h ->
    val own = own(h)
    List(25) { val r = it / 5; val c = it % 5; val (t, s, a) = if (c < 3) SHARED[r * 3 + c] else own[r * 2 + c - 3]; Upgrade(t, s, a, h, COST[r]) }
}
