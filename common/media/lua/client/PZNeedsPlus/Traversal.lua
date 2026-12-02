-- Optional A-Life integration. No world scans, NPC creation or pathfinder replacement.
local Settings = require "PZNeedsPlus/Settings"
local RopeRouting = require "PZNeedsPlus/RopeRouting"
local Traversal = {}
local installed = false
local nextRefresh = 0
local modes = {crawl = "inherit", ladders = "inherit"}
local saved = setmetatable({}, {__mode = "k"})
local hooked = setmetatable({}, {__mode = "k"})

local function singlePlayer()
    return not (type(isClient) == "function" and isClient())
        and not (type(isServer) == "function" and isServer())
end

local function hook(owner, key, feature)
    if type(owner) ~= "table" or type(owner[key]) ~= "function" then return end
    if hooked[owner] then return end
    local original = owner[key]
    local wrapper = function(name, ...)
        if name == feature and modes.ladders ~= "inherit" then
            -- Explicit source tables belong to A-Life's previews/admin checks.
            local source = ...
            if source == nil then return modes.ladders == "allow" end
        end
        return original(name, ...)
    end
    owner[key] = wrapper
    hooked[owner] = {key=key,original=original,wrapper=wrapper}
end

local function unhook()
    for module, row in pairs(hooked) do
        if module[row.key] == row.wrapper then module[row.key] = row.original end
        hooked[module] = nil
    end
end
local function restoreCrawling()
    for body, row in pairs(saved) do
        local ok = pcall(function()
            if body:getID() == row.id then
                local current = body:isCanCrawlUnderVehicle()
                if current == row.applied and current ~= row.original then
                    body:setCanCrawlUnderVehicle(row.original)
                end
            end
        end)
        if ok then saved[body] = nil end
    end
end

local function refresh()
    local now = getTimestampMs()
    if now < nextRefresh and now >= nextRefresh - 500 then return end
    nextRefresh = now + 500
    local master = Settings.traversalEnabled()
    if PZNeedsPlusAPI then
        local api = PZNeedsPlusAPI.getInstance()
        if api.configureTraversal then api:configureTraversal(master) end
        if api.npcRopeTick then api:npcRopeTick(now) end
    end
    RopeRouting.configure(master and Settings.npcRopes())
    modes.crawl = master and Settings.traversalMode("zombieVehicleCrawl") or "inherit"
    modes.ladders = master and Settings.traversalMode("npcLadders") or "inherit"
    if modes.crawl == "inherit" then restoreCrawling() end
    if not master then unhook(); return end
    local alife = ProjectALife
    if type(alife) == "table" then
        hook(alife.Experiments, "enabled", "npc_ladders")
        hook(alife.Options, "flag", "NPC_Ladders")
    end
end

local function npc(body)
    local alife = ProjectALife
    local executor = alife and alife.Executor
    if executor and executor.byShell and executor.byShell[body] then return true end
    local data = body:getModData()
    return data and (data.ProjectALifeOwned == true or data.ProjectALifeActor == true
        or data.ProjectALifeUID ~= nil or data.PersonalKnoxNPC == true)
end

local function zombieUpdate(body)
    if not body then return end
    local row = saved[body]
    if modes.crawl == "inherit" and not row then return end
    if body:isDead() then saved[body] = nil; return end
    if type(body.isCanCrawlUnderVehicle) ~= "function"
        or type(body.setCanCrawlUnderVehicle) ~= "function" then return end
    local id = body:getID()
    if row and row.id ~= id then saved[body] = nil; row = nil end
    if npc(body) or modes.crawl == "inherit" then
        if row then
            -- Do not overwrite another mod's subsequent change.
            local current = body:isCanCrawlUnderVehicle()
            if current == row.applied and current ~= row.original then
                body:setCanCrawlUnderVehicle(row.original)
            end
            saved[body] = nil
        end
        return
    end
    if not row then
        row = {id = id, original = body:isCanCrawlUnderVehicle()}
        saved[body] = row
    end
    local target = modes.crawl == "allow"
    if body:isCanCrawlUnderVehicle() ~= target then body:setCanCrawlUnderVehicle(target) end
    row.applied = target
end

function Traversal.install()
    if installed or not singlePlayer() then return end
    installed = true
    refresh()
    Events.OnTick.Add(refresh)
    Events.OnZombieUpdate.Add(zombieUpdate)
    Events.OnGameStart.Add(function()
        saved = setmetatable({}, {__mode = "k"})
        nextRefresh = 0
        refresh()
    end)
end

return Traversal
