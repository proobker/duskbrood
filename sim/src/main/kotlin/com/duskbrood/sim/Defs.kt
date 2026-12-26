package com.duskbrood.sim

/** Every sprite in atlas.png. The atlas stores each as a horizontal strip of [frames] cells, w x h pixels each. */
enum class Spr(val w: Int, val h: Int, val frames: Int = 1) {
    HERO_WARDEN(16, 20, 4), HERO_REAPER(16, 20, 4), HERO_WITCH(16, 20, 4), HERO_STORM(16, 20, 4),
    HERO_FROST(16, 20, 4), HERO_SOUL(16, 20, 4), HERO_STAR(16, 20, 4), HERO_BONE(16, 20, 4),
    HERO_HUNT(16, 20, 4), HERO_MOON(16, 20, 4), HERO_RAVEN(16, 20, 4), HERO_THORN(16, 20, 4),
    HERO_SUN(16, 20, 4), HERO_THIEF(16, 20, 4), HERO_MONK(16, 20, 4), HERO_TIDE(16, 20, 4),
    HERO_PLAGUE(16, 20, 4), HERO_PYRE(16, 20, 4), HERO_KNIGHT(16, 20, 4), HERO_VAMP(16, 20, 4),
    E_BAT(16, 12, 2), E_GHOUL(16, 18, 2), E_SKELETON(16, 18, 2), E_WISP(12, 14, 2),
    E_SPIDER(18, 12, 2), E_KNIGHT(20, 22, 2), E_SHADE(16, 20, 2), E_BRUTE(26, 26, 2),
    B_STAG(44, 44, 2), B_WIDOW(48, 40, 2), B_BROOD(56, 56, 2),
    S_BOLT(10, 8), S_FIREBALL(14, 12), S_SCYTHE(44, 32), S_REAPER(56, 44), S_HALO(96, 96), S_SUN(96, 96),
    S_RAVEN(14, 12, 2), S_PHOENIX(18, 16, 2), S_THORN(12, 6), S_SPEAR(18, 8),
    S_LIGHTNING(16, 96, 2), S_FLASK(8, 10), S_PUDDLE(48, 48), S_PLAGUE(48, 48), S_MOON(18, 18), S_ECLIPSE(28, 28),
    S_NOVA(96, 96), S_SOUL(12, 12, 2), S_METEOR(18, 22), S_BLAST(48, 48), S_TOTEM(14, 22), S_BONE(12, 6),
    S_ENEMY(8, 8),
    GEM_BLUE(7, 8), GEM_GREEN(8, 10), GEM_RED(10, 12), COIN(8, 8, 4), MEAT(12, 10), MAGNET(12, 12), BOMB(12, 13), CHEST(20, 16, 2),
    W_BOLT(16, 16), W_SCYTHE(16, 16), W_HALO(16, 16), W_RAVENS(16, 16), W_THORNS(16, 16), W_STORM(16, 16), W_FLASK(16, 16), W_MOON(16, 16),
    W_FROST(16, 16), W_SOULS(16, 16), W_STAR(16, 16), W_TOTEM(16, 16),
    P_FANG(16, 16), P_GLASS(16, 16), P_CANDLE(16, 16), P_FEATHER(16, 16), P_HEART(16, 16), P_BOOTS(16, 16), P_LODE(16, 16), P_COIN(16, 16),
    I_LOCK(16, 16), I_SKULL(16, 16), I_STAR(16, 16), I_CLOCK(16, 16), I_PAUSE(16, 16), I_REROLL(16, 16),
    I_SWORDS(16, 16), I_HELM(16, 16), I_MAP(16, 16), I_ANVIL(16, 16), I_CHALICE(16, 16), I_GEAR(16, 16, 2), I_BACK(16, 16), I_CHECK(16, 16),
    I_SOUND(16, 16), I_MUSIC(16, 16), I_BUZZ(16, 16), I_SHAKE(16, 16), I_SCROLL(16, 16), I_EXIT(16, 16), I_CROWN(16, 16), I_SHIELD(16, 16), I_SPARK(16, 16),
    TORCH(12, 26, 4), CORNER(7, 7),
    TILE_WOODS(32, 32, 4), TILE_CRYPT(32, 32, 4), TILE_ASH(32, 32, 4),
    SHADOW(16, 6), PIXEL(1, 1), GLOW(64, 64),
    LOGO(160, 48);
}

enum class Sfx { SHOOT, SWING, ZAP, HIT, KILL, HURT, GEM, COIN, LEVEL, CHEST, EVOLVE, BOSS, BOMB, HEAL, CLICK, WIN, LOSE }

enum class Passive(val title: String, val desc: String, val icon: Spr) {
    MIGHT("Wolf Fang", "+12% damage", Spr.P_FANG),
    HASTE("Hourglass", "Attack 8% faster", Spr.P_GLASS),
    AREA("Wide Candle", "+12% attack size", Spr.P_CANDLE),
    VELOCITY("Hawk Feather", "+15% projectile speed", Spr.P_FEATHER),
    VIGOR("Iron Heart", "+20% max health, slow regen", Spr.P_HEART),
    SWIFT("Wind Boots", "+9% move speed", Spr.P_BOOTS),
    PULL("Lodestone", "+35% pickup range", Spr.P_LODE),
    LUCK("Raven Coin", "+20% gold, +5% crit", Spr.P_COIN);
}

const val WEAPON_MAX = 6
const val PASSIVE_MAX = 4
const val SLOTS = 4

/** Evolves (from a chest) at WEAPON_MAX while holding [partner] at any level. */
enum class Weapon(
    val title: String, val desc: String, val icon: Spr, val partner: Passive,
    val evoTitle: String, val evoDesc: String,
) {
    BOLT("Ember Bolt", "Fires at the nearest foe", Spr.W_BOLT, Passive.HASTE, "Inferno Volley", "Endless piercing fireballs"),
    SCYTHE("Grave Scythe", "Wide sweeps to each side", Spr.W_SCYTHE, Passive.VIGOR, "Soul Reaper", "Huge sweeps that heal you"),
    HALO("Lantern Halo", "Burns everything close by", Spr.W_HALO, Passive.AREA, "Midnight Sun", "Vast aura that slows foes"),
    RAVENS("Bone Ravens", "Birds circle and strike", Spr.W_RAVENS, Passive.SWIFT, "Phoenix Flock", "Burning birds that never rest"),
    THORNS("Thorn Ring", "Bursts out in all directions", Spr.W_THORNS, Passive.VELOCITY, "Briar Storm", "Piercing spears everywhere"),
    STORM("Storm Call", "Lightning hits random foes", Spr.W_STORM, Passive.LUCK, "Skybreaker", "Chained bolts, always critical"),
    FLASK("Hex Flask", "Leaves pools of poison", Spr.W_FLASK, Passive.PULL, "Plague Sea", "Roaming pools that grow"),
    MOON("Moon Disc", "Flies out and returns", Spr.W_MOON, Passive.MIGHT, "Eclipse", "Giant discs that shred all"),
    FROST("Frost Nova", "Icy bursts that slow foes", Spr.W_FROST, Passive.AREA, "Endless Winter", "Vast bursts that freeze solid"),
    SOULS("Soul Seekers", "Spirits that hunt foes", Spr.W_SOULS, Passive.LUCK, "Restless Dead", "A swarm that passes through all"),
    STAR("Falling Star", "Meteors crash onto foes", Spr.W_STAR, Passive.MIGHT, "Starfall", "The whole sky comes down"),
    TOTEM("Bone Totem", "Plants a totem that shoots", Spr.W_TOTEM, Passive.VIGOR, "Ossuary", "Totem groves, piercing bones"),
}

/** [skill] is cast by tapping its button, then recharges for [skillCd] seconds. It grows with the level. Saves store the position, so add new ones at the end. */
enum class Hero(
    val title: String, val desc: String, val spr: Spr, val weapon: Weapon, val cost: Int,
    val skill: String, val skillDesc: String, val skillCd: Float,
    /** what [desc] promises */ vararg val trait: Pair<Stat, Float>,
) {
    WARDEN("Warden", "Balanced. +10% XP", Spr.HERO_WARDEN, Weapon.BOLT, 0, "Lantern Flare", "Burns foes around you and hurls them back", 30f, Stat.XP to .1f),
    REAPER("Reaper", "+30% health, 8% slower", Spr.HERO_REAPER, Weapon.SCYTHE, 400, "Blood Harvest", "Cuts all around you and heals per foe hit", 35f, Stat.HEALTH to .3f, Stat.SPEED to -.08f),
    WITCH("Hexwitch", "+20% attack size", Spr.HERO_WITCH, Weapon.FLASK, 900, "Witching Hour", "Rings you with eight poison pools", 30f, Stat.AREA to .2f),
    STORM("Stormcaller", "15% faster hits, -20% health", Spr.HERO_STORM, Weapon.STORM, 1600, "Tempest", "Fourteen lightning strikes at once", 30f, Stat.HASTE to .15f, Stat.HEALTH to -.2f),
    FROST("Frostborn", "Takes 15% less damage", Spr.HERO_FROST, Weapon.FROST, 2200, "Deep Freeze", "Freezes every foe in sight", 35f, Stat.ARMOR to .15f),
    SOUL("Gravecaller", "+10% critical chance", Spr.HERO_SOUL, Weapon.SOULS, 2800, "Soul Swarm", "Releases sixteen hunting spirits", 30f, Stat.CRIT to .1f),
    STAR("Stargazer", "+15% damage, -15% health", Spr.HERO_STAR, Weapon.STAR, 3500, "Cataclysm", "Ten great meteors strike at once", 32f, Stat.DAMAGE to .15f, Stat.HEALTH to -.15f),
    BONE("Bonewright", "+30% gold", Spr.HERO_BONE, Weapon.TOTEM, 4500, "Bone Bastion", "Four totems, and two seconds unharmed", 35f, Stat.GOLD to .3f),
    HUNT("Beast Hunter", "+30% damage to bosses, elites", Spr.HERO_HUNT, Weapon.THORNS, 650, "Spear Volley", "Nine piercing spears at the nearest foe", 28f, Stat.SLAYER to .3f),
    MOON("Moonblade", "Dodges 10% of all hits", Spr.HERO_MOON, Weapon.MOON, 1200, "Full Moon", "Eight discs fly out and return", 30f, Stat.DODGE to .1f),
    RAVEN("Ravenlord", "+1 raven, +40% raven damage", Spr.HERO_RAVEN, Weapon.RAVENS, 1900, "Dark Flock", "Twenty ravens dive at your foes", 30f, Stat.W_COUNT to 1f, Stat.W_DAMAGE to .4f),
    THORN("Briarheart", "Foes that hit you get hurt", Spr.HERO_THORN, Weapon.THORNS, 2500, "Overgrowth", "Three rings of spears burst out", 30f, Stat.SPIKES to 15f),
    SUN("Sunpriest", "+25% halo size, slow healing", Spr.HERO_SUN, Weapon.HALO, 3100, "Daybreak", "Sears every foe in sight and heals you", 35f, Stat.W_SIZE to .25f, Stat.REGEN to .5f),
    THIEF("Cutpurse", "+50% gold, -10% health", Spr.HERO_THIEF, Weapon.MOON, 3800, "Shakedown", "Hits eight foes and knocks coins out of them", 30f, Stat.GOLD to .5f, Stat.HEALTH to -.1f),
    MONK("Dawn Monk", "+15% halo size, +50% crit damage", Spr.HERO_MONK, Weapon.HALO, 4200, "Hundred Palms", "Critical blows to thirty foes around you", 30f, Stat.W_SIZE to .15f, Stat.CRIT_DAMAGE to .5f),
    TIDE("Tidecaller", "+40% pickup range, +5% XP", Spr.HERO_TIDE, Weapon.FROST, 4900, "Riptide", "Hurls every foe back and pulls in all loot", 35f, Stat.PICKUP to .4f, Stat.XP to .05f),
    PLAGUE("Plague Doctor", "Every kill heals a little", Spr.HERO_PLAGUE, Weapon.FLASK, 5400, "Epidemic", "Throws poison at ten foes at once", 30f, Stat.LEECH to .06f),
    PYRE("Pyromancer", "+30% skill damage", Spr.HERO_PYRE, Weapon.BOLT, 5900, "Firestorm", "A spiral of twenty-four fireballs", 30f, Stat.S_DAMAGE to .3f),
    KNIGHT("Fallen Knight", "Takes 25% less, 10% slower", Spr.HERO_KNIGHT, Weapon.SCYTHE, 6500, "Iron Vow", "Smashes foes back, four seconds unharmed", 35f, Stat.ARMOR to .25f, Stat.SPEED to -.1f),
    VAMP("Duskborn", "+25% damage below half health", Spr.HERO_VAMP, Weapon.SOULS, 7000, "Blood Rite", "Hurts foes near you, then attack 60% faster for six seconds", 32f, Stat.RAGE to .25f),
}

enum class Stage(val title: String, val desc: String, val tile: Spr) {
    WOODS("Hollow Woods", "Where the brood first stirred", Spr.TILE_WOODS),
    CRYPT("Drowned Crypt", "Tougher foes, +25% gold", Spr.TILE_CRYPT),
    ASH("Ashen Throne", "For the strongest. +60% gold", Spr.TILE_ASH),
}

/** Permanent upgrades. Price of the next rank is baseCost * (rank + 1). */
enum class Perk(val title: String, val desc: String, val icon: Spr, val max: Int, val baseCost: Int) {
    DAMAGE("Sharpened", "+5% damage", Spr.P_FANG, 5, 80),
    HEALTH("Hardy", "+10% max health", Spr.P_HEART, 5, 60),
    SPEED("Fleet", "+4% move speed", Spr.P_BOOTS, 3, 100),
    COOLDOWN("Restless", "Attack 4% faster", Spr.P_GLASS, 4, 150),
    MAGNET("Attuned", "+20% pickup range", Spr.P_LODE, 3, 60),
    GROWTH("Scholar", "+5% XP", Spr.I_STAR, 5, 100),
    GREED("Greedy", "+10% gold", Spr.P_COIN, 5, 80),
    REROLL("Fickle", "+1 reroll per run", Spr.I_REROLL, 3, 120),
    BANISH("Decisive", "+1 banish per run", Spr.I_SKULL, 3, 120),
    REVIVE("Undying", "Revive once per run", Spr.HERO_WARDEN, 1, 800),
}
