local Settings = {}
local page
local function tr(key, fallback)
    local ok, value = pcall(getText, key)
    if ok and value and value ~= key then return value end
    return fallback
end

local ok = pcall(require, "PZAPI/ModOptions")
if ok and PZAPI and PZAPI.ModOptions then
    page = PZAPI.ModOptions:getOptions("PZNeedsPlus")
        or PZAPI.ModOptions:create("PZNeedsPlus", tr("UI_PZNeedsPlus_Title", "PZ Needs Plus"))
    local function tick(key, label, default)
        if not page:getOption(key) then page:addTickBox(key, label, default, "") end
    end
    tick("traversalEnabled", tr("UI_PZNeedsPlus_TraversalEnabled", "Enable our movement mechanisms"), true)
    tick("npcRopes", tr("UI_PZNeedsPlus_NpcRopes", "A-Life NPC rope route fallback (experimental)"), false)
    tick("autoEat", tr("UI_PZNeedsPlus_AutoEat", "Auto eat outside combat"), true)
    tick("autoDrink", tr("UI_PZNeedsPlus_AutoDrink", "Auto drink outside combat"), true)
    tick("autoHeal", tr("UI_PZNeedsPlus_AutoHeal", "Auto bandage / pain relief"), true)
    tick("infiniteDurability", tr("UI_PZNeedsPlus_InfiniteDurability", "Infinite weapon condition"), true)
    tick("infiniteAmmo", tr("UI_PZNeedsPlus_InfiniteAmmo", "Infinite ammo reserve"), true)
    tick("infiniteMagazine", tr("UI_PZNeedsPlus_InfiniteMagazine", "Refill magazine instantly (no reload needed)"), false)
    tick("autoReload", tr("UI_PZNeedsPlus_AutoReload", "Auto reload empty / partial magazine"), true)
    tick("combatRecovery", tr("UI_PZNeedsPlus_CombatRecovery", "Use separate combat recovery settings"), false)
    for _, row in ipairs({
        {"combatEndurance", "UI_PZNeedsPlus_CombatEndurance", "Endurance drain reduction in combat", 20},
        {"combatFatigue", "UI_PZNeedsPlus_CombatFatigue", "Fatigue gain reduction in combat", 0},
    }) do
        if not page:getOption(row[1]) then
            page:addSlider(row[1], tr(row[2], row[3]), 0, 90, 1, row[4], "")
        end
    end
    for _, row in ipairs({
        {"zombieVehicleCrawl", "UI_PZNeedsPlus_ZombieVehicleCrawl", "Zombies: crawl under vehicles"},
        {"npcLadders", "UI_PZNeedsPlus_NpcLadders", "A-Life NPCs: vanilla ladders (experimental)"},
    }) do
        if not page:getOption(row[1]) then
            local combo = page:addComboBox(row[1], tr(row[2], row[3]), "")
            combo:addItem("UI_PZNeedsPlus_ModeInherit", true)
            combo:addItem("UI_PZNeedsPlus_ModeAllow")
            combo:addItem("UI_PZNeedsPlus_ModeDeny")
        end
    end
    if page and not page:getOption("materialWeightReduction") then
        local combo = page:addComboBox("materialWeightReduction", tr("UI_PZNeedsPlus_MaterialWeight", "Material weight reduction"), "")
        combo:addItem("UI_PZNeedsPlus_Weight0")
        combo:addItem("UI_PZNeedsPlus_Weight20", true)
        combo:addItem("UI_PZNeedsPlus_Weight50")
        combo:addItem("UI_PZNeedsPlus_Weight100")
    end
    if page and not page:getOption("enduranceReduction") then
        local combo = page:addComboBox("enduranceReduction", tr("UI_PZNeedsPlus_Endurance", "Endurance drain reduction"), "")
        combo:addItem("UI_PZNeedsPlus_Weight0")
        combo:addItem("UI_PZNeedsPlus_Weight20", true)
        combo:addItem("UI_PZNeedsPlus_Weight50")
        combo:addItem("UI_PZNeedsPlus_Weight100")
    end
    if page and not page:getOption("carryWeight") then
        local combo = page:addComboBox("carryWeight", tr("UI_PZNeedsPlus_CarryWeight", "Carry weight"), "")
        combo:addItem("UI_PZNeedsPlus_Carry1", true)
        combo:addItem("UI_PZNeedsPlus_Carry2")
        combo:addItem("UI_PZNeedsPlus_Carry3")
        combo:addItem("UI_PZNeedsPlus_Carry7")
    end
    if page and not page:getOption("animationSpeed") then
        local combo = page:addComboBox("animationSpeed", tr("UI_PZNeedsPlus_AnimationSpeed", "Eat/drink animation speed"), "")
        combo:addItem("UI_PZNeedsPlus_AnimationFast")
        combo:addItem("UI_PZNeedsPlus_AnimationMedium", true)
        combo:addItem("UI_PZNeedsPlus_AnimationLong")
    end
end

local DEFAULTS = {
    traversalEnabled = true, npcRopes = false,
    autoEat = true, autoDrink = true, autoHeal = true,
    infiniteDurability = true, infiniteAmmo = true,
    infiniteMagazine = false, autoReload = true, animationSpeed = 2, materialWeightReduction = 2, enduranceReduction = 2, carryWeight = 1,
    zombieVehicleCrawl = 1, npcLadders = 1,
    combatRecovery = false, combatEndurance = 20, combatFatigue = 0,
}

local function value(key)
    local option = page and page:getOption(key)
    if option then
        local okv, v = pcall(function() return option:getValue() end)
        if okv and v ~= nil then return v end
    end
    return DEFAULTS[key]
end

function Settings.traversalEnabled() return value("traversalEnabled") == true end
function Settings.npcRopes() return value("npcRopes") == true end
function Settings.autoEat() return value("autoEat") == true end
function Settings.autoDrink() return value("autoDrink") == true end
function Settings.autoHeal() return value("autoHeal") == true end
function Settings.infiniteDurability() return value("infiniteDurability") == true end
function Settings.infiniteAmmo() return value("infiniteAmmo") == true end
function Settings.infiniteMagazine() return value("infiniteMagazine") == true end
function Settings.autoReload() return value("autoReload") == true end
local function choice(key, values, fallback)
    local index = tonumber(value(key))
    if not index or index ~= math.floor(index) then return fallback end
    return values[index] or fallback
end
function Settings.enduranceReduction()
    return choice("enduranceReduction", {0, 20, 50, 100}, 20)
end
function Settings.enduranceFactor() return Settings.enduranceReduction() / 100 end
function Settings.carryWeightMultiplier()
    return choice("carryWeight", {1, 2, 3, 7}, 1)
end
function Settings.materialWeightReduction()
    return choice("materialWeightReduction", {0, 20, 50, 100}, 20)
end
function Settings.materialWeightFactor() return (100 - Settings.materialWeightReduction()) / 100 end
function Settings.animationSpeed()
    return choice("animationSpeed", {0, 1, 2}, 1)
end
function Settings.combatRecovery() return value("combatRecovery") == true end
local function percent(key, fallback)
    local v = tonumber(value(key))
    if not v or v ~= v then return fallback end
    return math.max(0, math.min(90, math.floor(v)))
end
function Settings.combatEndurance() return percent("combatEndurance", 20) end
function Settings.combatFatigue() return percent("combatFatigue", 0) end
function Settings.traversalMode(key)
    return choice(key, {"inherit", "allow", "deny"}, "inherit")
end

return Settings
