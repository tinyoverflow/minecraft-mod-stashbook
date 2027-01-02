package me.tinyoverflow.stashbook.client

import me.tinyoverflow.stashbook.core.Groups
import me.tinyoverflow.stashbook.core.ItemKey
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.tags.TagKey
import net.minecraft.world.item.CreativeModeTab
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack

/**
 * Gruppen für Etiketten. Die meisten sind Item-Tags von Minecraft, die jeder Server mitschickt: Neue Holzarten und
 * die Blöcke anderer Mods gehören damit von selbst dazu.
 */
object ItemGroups : Groups {
    private class Group(val id: String, val matches: (String, Item) -> Boolean)

    private const val TAB = "tab/"
    private const val SPAWN_EGGS = ".*_spawn_egg"

    /** Die feinere steht immer vor der gröberen. */
    private val all = listOf(
        group("wooden_stairs"),
        group("wool_stairs"),
        group("concrete_stairs"),
        group("stairs"),
        group("wooden_slabs"),
        group("wool_slabs"),
        group("concrete_slabs"),
        group("slabs"),
        group("wooden_fences"),
        group("fences"),
        group("fence_gates"),
        group("wooden_doors"),
        group("doors"),
        group("wooden_trapdoors"),
        group("trapdoors"),
        group("wooden_buttons"),
        group("buttons"),
        group("wooden_pressure_plates"),
        group("wooden_shelves"),
        group("planks"),
        group("logs"),
        group("leaves"),
        group("saplings"),
        group("hanging_signs"),
        group("signs"),
        group("boats"),
        group("walls"),
        group("bars"),
        group("chains"),
        group("lanterns"),
        group("stone_bricks"),
        group("wool"),
        group("wool_carpets"),
        group("cushions"),
        group("beds", anyOf("beds") or named(".*_bed")),
        group("banners"),
        group("candles"),
        group("glass", { id, _ -> id == "glass" || id == "tinted_glass" || id.endsWith("_stained_glass") }),
        group("glass_panes", { id, _ -> id.endsWith("glass_pane") }),
        group("concrete"),
        group("concrete_powders"),
        group("glazed_terracotta"),
        group("terracotta"),
        group("dyes"),
        group("small_flowers"),
        group("flowers"),
        group("sand"),
        group("dirt"),
        group("ores", { id, _ -> id.endsWith("_ore") || id == "ancient_debris" }),
        group("rails"),
        group("copper_chests"),
        group("shulker_boxes"),
        group("bundles"),
        group("skulls"),
        group("swords"),
        group("spears"),
        group("pickaxes"),
        group("axes"),
        group("shovels"),
        group("hoes"),
        group("head_armor"),
        group("chest_armor"),
        group("leg_armor"),
        group("foot_armor"),
        group("tools", anyOf("swords", "spears", "pickaxes", "axes", "shovels", "hoes") or named("bow|crossbow|trident|mace|shield|shears|flint_and_steel|fishing_rod|brush")),
        group("armor", anyOf("head_armor", "chest_armor", "leg_armor", "foot_armor")),
        group("arrows"),
        group("potions", { id, _ -> id.endsWith("potion") }),
        group("enchanted_books", { id, _ -> id == "enchanted_book" }),
        group("music_discs", { _, item -> item.components().has(DataComponents.JUKEBOX_PLAYABLE) }),
        group("seeds", anyOf("villager_plantable_seeds")),
        group("eggs"),
        group("fishes"),
        group("meat"),
        group("food", { id, item -> id == "cake" || item.components().has(DataComponents.FOOD) }),
        // Nach Art und Verwendung, dafür hat Minecraft keine Tags.
        named("pressure_plates", ".*_pressure_plate"),
        named("chests", "(.*_)?chest"),
        named("containers", "(.*_)?chest|barrel|(.*_)?shulker_box"),
        named("pistons", "(.*_)?piston"),
        named("minecarts", "(.*_)?minecart"),
        named("lightning_rods", "(.*_)?lightning_rod"),
        named("copper_bulbs", "(.*_)?copper_bulb"),
        named("sculk", "(.*_)?sculk(_.*)?"),
        named("redstone_parts", "redstone|redstone_(torch|block|lamp)|repeater|comparator|observer|(.*_)?piston|lever|tripwire_hook|daylight_detector|target|dispenser|dropper|hopper|crafter|note_block|slime_block|honey_block|(calibrated_)?sculk_sensor|(.*_)?copper_bulb|(.*_)?lightning_rod|trapped_chest|tnt|.*_button|.*_pressure_plate|.*rail"),
        named("torches", "(.*_)?torch"),
        named("campfires", "(.*_)?campfire"),
        named("froglights", ".*_froglight"),
        named("lights", "(.*_)?torch|(.*_)?lantern|(.*_)?candle|(.*_)?campfire|.*_froglight|glowstone|shroomlight|end_rod|redstone_lamp|(.*_)?copper_bulb|beacon"),
        named("anvils", "(.*_)?anvil"),
        named("furnaces", "(blast_)?furnace|smoker"),
        named("workstations", "(blast_)?furnace|smoker|(crafting|cartography|fletching|smithing|enchanting)_table|stonecutter|grindstone|loom|lectern|composter|brewing_stand|cauldron|(.*_)?anvil|crafter|jukebox|lodestone|respawn_anchor|beacon|conduit|bell"),
        named("bookshelves", "(chiseled_)?bookshelf"),
        named("books", "book|.*_book|(chiseled_)?bookshelf|paper"),
        named("maps", "map|.*_map"),
        named("buckets", "bucket|.*_bucket"),
        named("harnesses", ".*_harness"),
        named("animal_armor", ".*_horse_armor|.*_nautilus_armor|wolf_armor"),
        named("animal_gear", ".*_horse_armor|.*_nautilus_armor|wolf_armor|.*_harness|saddle|lead|name_tag|.*_on_a_stick|hay_block"),
        named("pottery_sherds", ".*_pottery_sherd"),
        named("smithing_templates", ".*_smithing_template"),
        named("banner_patterns", ".*_banner_pattern"),
        named("keys", "(ominous_)?trial_key|ominous_bottle|vault|trial_spawner|heavy_core|(breeze|wind)_.*"),
        named("fireworks", "firework_.*|fire_charge|gunpowder|tnt"),
        named("ranged_weapons", "bow|crossbow|trident|(.*_)?arrow|wind_charge"),
        named("travel", "elytra|firework_rocket|ender_pearl|(recovery_)?compass|clock|spyglass|map|filled_map|totem_of_undying|goat_horn|lead|saddle"),
        named("corals", "(?!dead_).*_coral(_fan|_block)?"),
        named("dead_corals", "dead_.*_coral(_fan|_block)?"),
        named("all_corals", ".*_coral(_fan|_block)?"),
        named("sea", ".*_coral(_fan|_block)?|sea_pickle|seagrass|(dried_)?kelp(_block)?|(wet_)?sponge|lily_pad|frogspawn|nautilus_shell|heart_of_the_sea|conduit|turtle_(egg|scute)|sea_lantern|prismarine_(shard|crystals)|(glow_)?ink_sac"),
        named("mushrooms", "(red|brown)_mushroom(_block)?|mushroom_stem|shelf_mushroom|(crimson|warped)_fungus|(nether|warped)_wart(_block)?"),
        named("ice", "(.*_)?ice"),
        named("snow", "snow|snow_block|snowball|powder_snow_bucket|(.*_)?ice"),
        named("moss", "(pale_)?(moss_block|moss_carpet|hanging_moss)"),
        named("grass", "(.*_)?(grass|fern|bush|dripleaf|roots|sprouts|shrub)|(.*_)?vines?|(.*_)?hanging_moss|glow_lichen|leaf_litter|(pale_)?(moss_block|moss_carpet)|seagrass|lily_pad|cactus|sugar_cane|(chorus)_plant|cobweb"),
        named("soil", "dirt_path|farmland|grass_block|podzol|mycelium|(coarse|rooted)_dirt|dirt|.*_nylium|(muddy_)?mangrove_roots|mud|clay|(suspicious_)?gravel|flint|(red_|suspicious_)?sand|soul_(sand|soil)|(pale_)?moss_block|clay_ball"),
        named("pumpkins", "(carved_)?pumpkin|jack_o_lantern|melon|(pumpkin|melon)_seeds|melon_slice|pumpkin_pie"),
        named("crops", "wheat|carrot|potato|beetroot|melon_slice|melon|pumpkin|sugar_cane|cactus|cocoa_beans|nether_wart|bamboo|(sweet|glow)_berries|apple|kelp|chorus_fruit|.*_seeds|hay_block|torchflower|pitcher_(pod|plant)|(red|brown)_mushroom|poisonous_potato"),
        named("honey", "honey.*|bee_nest|beehive"),
        named("ingots", ".*_ingot|brick|nether_brick|resin_brick"),
        named("nuggets", ".*_nugget"),
        named("raw_metals", "raw_.*|netherite_scrap|ancient_debris"),
        named("gems", "diamond|emerald|lapis_lazuli|quartz|amethyst_shard|echo_shard|prismarine_(shard|crystals)|nether_star"),
        named("resource_blocks", "(iron|gold|diamond|emerald|lapis|coal|netherite|redstone|copper|raw_iron|raw_gold|raw_copper)_block"),
        named("resources", ".*_ingot|.*_nugget|raw_(iron|gold|copper)|netherite_scrap|diamond|emerald|lapis_lazuli|quartz|amethyst_shard|echo_shard|coal|charcoal|redstone|glowstone_dust|flint"),
        named("brewing", "nether_wart|blaze_(powder|rod)|ghast_tear|magma_cream|(fermented_)?spider_eye|glistering_melon_slice|golden_carrot|rabbit_foot|phantom_membrane|dragon_breath|glass_bottle|sugar|gunpowder|redstone|glowstone_dust|turtle_helmet|pufferfish|breeze_rod|brewing_stand|slime_block|cobweb"),
        named("mob_drops", "rotten_flesh|bone(_meal|_block)?|string|spider_eye|gunpowder|ender_(pearl|eye)|slime_ball|slime_block|blaze_(rod|powder)|breeze_rod|ghast_tear|phantom_membrane|magma_cream|shulker_shell|leather|feather|rabbit_(hide|foot)|(glow_)?ink_sac|(armadillo|turtle)_scute|nautilus_shell|dried_ghast|nether_star|experience_bottle|honeycomb|egg|(blue|brown|sniffer)_egg"),
        named("crafting_parts", "stick|bowl|string|paper|sugar|leather|feather|(.*_)?brick|disc_fragment_5|resin_clump|clay_ball|popped_chorus_fruit|nether_star|heavy_core|shulker_shell|flint|honeycomb|bone_meal"),
        named("decoration", "(glow_)?item_frame|painting|armor_stand|flower_pot|decorated_pot|(.*_)?copper_golem_statue|ladder|scaffolding|bell|jukebox|end_crystal|cobweb|dragon_egg|cake|lodestone|.*_(cluster|bud)"),
        // Nach Holzart.
        named("wood_oak", "(?!.*(dark|pale)_oak)(.*_)?oak_.*"),
        named("wood_spruce", "(.*_)?spruce_.*"),
        named("wood_birch", "(.*_)?birch_.*"),
        named("wood_jungle", "(?!.*(map|pyramid))(.*_)?jungle_.*"),
        named("wood_acacia", "(.*_)?acacia_.*"),
        named("wood_dark_oak", "(.*_)?dark_oak_.*"),
        named("wood_pale_oak", "(.*_)?pale_oak_.*"),
        named("wood_mangrove", "(.*_)?mangrove_.*"),
        named("wood_cherry", "(.*_)?cherry_.*"),
        named("wood_bamboo", "(.*_)?bamboo(_.*)?"),
        named("wood_poplar", "(.*_)?poplar_.*"),
        named("wood_crimson", "(.*_)?crimson_.*"),
        named("wood_warped", "(?!.*on_a_stick)(.*_)?warped_.*"),
        // Nach Material.
        named("material_red_sandstone", "(.*_)?red_sandstone(_.*)?"),
        named("material_sandstone", "(?!.*red_)(.*_)?sandstone(_.*)?"),
        named("material_stone", "(infested_)?(smooth_)?stone(_(slab|stairs|button|pressure_plate))?|(.*_)?(?<!end_)stone_brick(s|_.*)"),
        named("material_cobblestone", "(infested_|mossy_)?cobblestone(_.*)?"),
        named("material_andesite", "(.*_)?andesite(_.*)?"),
        named("material_diorite", "(.*_)?diorite(_.*)?"),
        named("material_granite", "(.*_)?granite(_.*)?"),
        named("material_deepslate", "(?!.*_ore$)(.*_)?deepslate(_.*)?"),
        named("material_tuff", "(.*_)?tuff(_.*)?"),
        named("material_blackstone", "(.*_)?blackstone(_.*)?"),
        named("material_basalt", "(.*_)?basalt"),
        named("material_nether_bricks", "(.*_)?nether_brick(s?)(_.*)?"),
        named("material_mud_bricks", "packed_mud|mud_brick.*"),
        named("material_bricks", "brick|bricks|brick_.*"),
        named("material_prismarine", "(.*_)?prismarine(_.*)?"),
        named("material_end_stone", "end_stone.*"),
        named("material_purpur", "purpur.*"),
        named("material_quartz", "(?!.*_ore$)(.*_)?quartz(_.*)?"),
        named("material_resin", "(.*_)?resin(_.*)?"),
        named("material_cinnabar", "(.*_)?cinnabar(_.*)?"),
        named("material_sulfur", "(.*_)?sulfur(_.*)?"),
        named("material_amethyst", "(.*_)?amethyst(_.*)?"),
        named("material_dripstone", ".*dripstone.*"),
        named("material_obsidian", "(.*_)?obsidian"),
        named("material_copper", "(.*_)?copper(_.*)?"),
        named("material_iron", "(.*_)?iron(_.*)?"),
        named("material_gold", "(.*_)?gold(en)?(_.*)?"),
        named("material_diamond", "(.*_)?diamond(_.*)?"),
        named("material_emerald", "(.*_)?emerald(_.*)?"),
        named("material_lapis", "(.*_)?lapis(_.*)?"),
        named("material_coal", "(.*_)?(char)?coal(_.*)?"),
        named("material_netherite", "netherite_.*|ancient_debris"),
        // Nach Herkunft.
        named("infested", "infested_.*"),
        named("natural_stone", "(smooth_)?stone|(mossy_)?cobblestone|(polished_)?(andesite|diorite|granite|deepslate|tuff|blackstone|basalt|cinnabar|sulfur)|cobbled_deepslate|smooth_basalt|calcite|dripstone_block|(crying_)?obsidian|netherrack|end_stone|magma_block|gilded_blackstone|(.*_)?sandstone"),
        named("nether", "(crimson|warped)_.*|nether(?!ite).*|(.*_)?blackstone(_.*)?|(.*_)?basalt|soul_.*|magma_block|glowstone.*|shroomlight|(twisting|weeping)_vines|.*quartz.*|red_nether_.*|blaze_.*|ghast_tear|crying_obsidian|(.*_)?nether_.*|ancient_debris"),
        named("end", "end_.*|ender_.*|purpur.*|(popped_)?chorus_.*|shulker_shell|(.*_)?shulker_box|dragon_.*|elytra"),
        named("spawn_eggs", SPAWN_EGGS),
    )
    private val ranks = all.withIndex().associate { (index, group) -> group.id to all.size - index + 1 }
    private val byId = all.associateBy { it.id }
    val ids: List<String> get() = all.map { it.id }
    private val icons = HashMap<String, ItemStack>()

    private fun group(id: String, matches: (String, Item) -> Boolean = anyOf(id)) = Group(id, matches)

    private fun named(id: String, pattern: String) = Group(id, named(pattern))

    /** Spawn-Eier heißen nach dem Tier und rutschten sonst mit hinein. */
    private fun named(pattern: String): (String, Item) -> Boolean {
        val regex = Regex(pattern)
        return { id, _ -> regex.matches(id) && (!id.endsWith("_spawn_egg") || pattern == SPAWN_EGGS) }
    }

    private infix fun ((String, Item) -> Boolean).or(other: (String, Item) -> Boolean): (String, Item) -> Boolean =
        { id, item -> this(id, item) || other(id, item) }

    private fun anyOf(vararg tags: String): (String, Item) -> Boolean {
        val keys = tags.map { TagKey.create(Registries.ITEM, Identifier.withDefaultNamespace(it)) }
        return { _, item -> keys.any(BuiltInRegistries.ITEM.wrapAsHolder(item)::`is`) }
    }

    private fun item(key: ItemKey): Item = BuiltInRegistries.ITEM.getValue(Identifier.parse(key.id))

    override fun rank(item: ItemKey, group: String): Int {
        if (group.startsWith(TAB)) return if (ItemCategories.of(item)?.let(::id) == group) 1 else 0
        val known = byId[group] ?: return 0
        return if (known.matches(item.id.substringAfter(':'), item(item))) ranks.getValue(group) else 0
    }

    /** Alle Gruppen des Items, die genaueste zuerst. Das Kreativmenü hilft nur aus, wenn sonst keine passt, etwa bei anderen Mods. */
    fun of(item: ItemKey): List<String> =
        all.map { it.id }.filter { rank(item, it) > 0 }.ifEmpty { listOfNotNull(ItemCategories.of(item)?.let(::id)) }

    /** Was alles zur Gruppe gehört, ohne Items, an die man nicht herankommt. */
    fun items(group: String): List<ItemStack> = BuiltInRegistries.ITEM.filter {
        val key = ItemKey(BuiltInRegistries.ITEM.getKey(it).toString())
        rank(key, group) > 0 && ItemCategories.of(key) != null
    }.map(::ItemStack)

    fun name(group: String): Component =
        if (group.startsWith(TAB)) tab(group)?.displayName ?: Component.literal(group.removePrefix(TAB))
        else Component.translatable("stashbook.label.group.$group")

    /** Das erste Item der Gruppe. */
    fun icon(group: String): ItemStack = icons.getOrPut(group) {
        if (group.startsWith(TAB)) return@getOrPut tab(group)?.iconItem ?: ItemStack.EMPTY
        val known = byId[group] ?: return@getOrPut ItemStack.EMPTY
        BuiltInRegistries.ITEM.firstOrNull { known.matches(BuiltInRegistries.ITEM.getKey(it).path, it) }?.let(::ItemStack) ?: ItemStack.EMPTY
    }

    private fun id(tab: CreativeModeTab) = TAB + BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab)
    private fun tab(group: String): CreativeModeTab? = BuiltInRegistries.CREATIVE_MODE_TAB.getValue(Identifier.parse(group.removePrefix(TAB)))
}
