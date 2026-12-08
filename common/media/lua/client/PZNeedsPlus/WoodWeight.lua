-- Zero weight for logs, planks, poles and wooden construction materials.
local WoodWeight = {}
local installed = false
local Settings = require "PZNeedsPlus/Settings"
local INTERVAL_MS = 15000
local last = 0

local function isWood(item)
    local full = ''
    pcall(function() full = item:getFullType() or '' end)
    full = full:lower()
    local kind = ''
    pcall(function() kind = item:getType() or '' end)
    kind = kind:lower()
    if (kind == 'log' or kind:match('^logstacks[234]$')) or kind:match('^plank%d*$') then return true end
    if kind == 'woodenpole' or kind:match('^woodenstick%d*$') or kind == 'fencepicket' then return true end
    -- B42 expects the ItemTag object, not its namespaced string ID.
    local logTag = ItemTag and ItemTag.LOG
    if not logTag then return false end
    local ok, tagged = pcall(function() return item:hasTag(logTag) end)
    return ok and tagged == true
end

local function apply(item, factor)
    local data = item:getModData()
    local base = data.PZNeedsPlusWoodBaseWeight
    if type(base) ~= 'number' or base <= 0 then
        base = item:getActualWeight()
        data.PZNeedsPlusWoodBaseWeight = base
    end
    local target = base * factor
    if math.abs(item:getActualWeight() - target) > 0.0001 then
        item:setActualWeight(target)
    end
end

local function scan(container, factor, budget, depth)
    if not container or depth > 2 or budget.n >= 400 then return end
    local items = container:getItems()
    for i = 0, items:size() - 1 do
        if budget.n >= 400 then return end
        local item = items:get(i)
        budget.n = budget.n + 1
        if isWood(item) then pcall(apply, item, factor) end
        if item:IsInventoryContainer() then scan(item:getInventory(), factor, budget, depth + 1) end
    end
end

local function tick()
    local player = getSpecificPlayer(0)
    if not player or player:isDead() then return end
    local now = getTimestampMs()
    if now - last < INTERVAL_MS then return end
    last = now
    local factor = Settings.materialWeightFactor()
    local budget = { n = 0 }
    scan(player:getInventory(), factor, budget, 0)
end

function WoodWeight.install()
    if installed then return end
    installed = true
    Events.OnGameStart.Add(function() last = 0 end)
    Events.OnPlayerUpdate.Add(function()
        local ok, err = pcall(tick)
        if not ok then print('[PZNeedsPlus] wood-weight error ' .. tostring(err)) end
    end)
end

return WoodWeight
