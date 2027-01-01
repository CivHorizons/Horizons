package net.civhorizons.horizons

/**
 * Ids of the items and blocks the scenarios use.
 */
internal object ScenarioItems {
    const val STONE = "Rock_Stone_Brick"
    const val CHEST = "Furniture_Village_Chest_Small"
    const val GRASS = "Plant_Grass_Sharp"
    const val PICKAXE = "Tool_Pickaxe_Iron"
    const val HATCHET = "Tool_Hatchet_Iron"

    // A hammer turns STONE into the next block of its set
    const val HAMMER = "Tool_Hammer_Crude"
    const val NEXT_STONE = "Rock_Stone_Brick_Decorative"

    const val HOE = "Tool_Hoe_Crude"
    const val DIRT = "Soil_Dirt"
    const val TILLED_DIRT = "Soil_Dirt_Tilled"

    // A half block, and what it becomes when another is placed on it
    const val HALF_STONE = "Rock_Stone_Brick_Half"
    const val WHOLE_HALF_STONE = "*Rock_Stone_Brick_Half_State_Definitions_Block"

    // A crop, and the state it is ripe in
    const val SICKLE = "Tool_Sickle_Crude"
    const val WHEAT = "Plant_Crop_Wheat_Block"
    const val RIPE = "StageFinal"
    const val RIPE_WHEAT = "*Plant_Crop_Wheat_Block_State_Definitions_StageFinal"

    // A tree, which fills the space right above its sapling as soon as it grows
    const val SAPLING = "Plant_Sapling_Birch"
    const val TREE_LEAVES = "Plant_Leaves_Birch"

    // A trap that needs water under it, the bait for it, and the trap once baited
    const val FISHING_TRAP = "Tool_Fishing_Trap"
    const val BAIT = "Tool_Trap_Bait"
    const val BAITED_TRAP = "*Tool_Fishing_Trap_State_Definitions_Baited"

    // A coop, a crate that carries one animal, and an animal the coop takes in
    const val COOP = "Coop_Chicken"
    const val CAPTURE_CRATE = "Tool_Capture_Crate"
    const val CHICKEN = "Chicken"

    // Leaves strewn on the ground, which other blocks can replace
    const val FALLEN_LEAVES = "Plant_Leaves_Autumn_Floor"

    const val DOOR = "Furniture_Village_Door"
    const val LARGE_CHEST = "Furniture_Village_Chest_Large"
    const val PLANKS = "Wood_Softwood_Planks"

    // Two blocks wide and four high, reaching +X and up from where it is placed
    const val WIDE_DOOR = "Furniture_Temple_Earth_Door"

    // Two blocks wide, two high and three long, reaching +X, up and +Z from where it is placed
    const val BED = "Furniture_Village_Bed"

    // A roof two blocks long, reaching -Z from where it is placed, and the corners two side by side become when another
    // is placed across their back or their front. A right corner reaches +X too, over the second roof.
    const val ROOF = "Cloth_Roof_Blue_Shallow"
    const val ROOF_CORNER = "*Cloth_Roof_Blue_Shallow_State_Definitions_Corner_Right"
    const val ROOF_INNER_CORNER = "*Cloth_Roof_Blue_Shallow_State_Definitions_Inverted_Corner_Right"

    // Blocks a player picks up and carries by using them
    const val POT = "Furniture_Goblin_Pot_Loot"
    const val EXPLOSIVE_BARREL = "Throwable_Explosive_Barrel"

    // Washed away by water, and needs a block under it
    const val TORCH = "Furniture_Crude_Torch"

    const val WORKBENCH = "Bench_WorkBench"
    const val FURNACE = "Bench_Furnace"

    // Crafted at a workbench, one second each
    const val TARGET = "Deco_Target"

    const val BUCKET = "Container_Bucket"
    const val WATER_BUCKET = "*Container_Bucket_State_Filled_Water"

    // Fluids: the still water a bucket holds, and fire
    const val WATER_SOURCE = "Water_Source"
    const val FIRE = "Fire"
}
