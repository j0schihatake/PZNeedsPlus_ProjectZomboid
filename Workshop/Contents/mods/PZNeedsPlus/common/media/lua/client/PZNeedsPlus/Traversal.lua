-- Optional A-Life integration. No world scans, NPC creation or pathfinder replacement.
local Settings = require "PZNeedsPlus/Settings"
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
    hooked[owner] = wrapper
end

local function refresh()
    local now = getTimestampMs()
    if now < nextRefresh and now >= nextRefresh - 500 then return end
    nextRefresh = now + 500
    if PZNeedsPlusAPI then
        local api = PZNeedsPlusAPI.getInstance()
        if api.npcRopeTick then api:npcRopeTick(now) end
    end
    modes.crawl = Settings.traversalMode("zombieVehicleCrawl")
    modes.ladders = Settings.traversalMode("npcLadders")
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
