-- Thin game-event bridge to the Java recovery core.
local Settings = require "PZNeedsPlus/Settings"
local Recovery = {}
local api
local installed = false
local nextConfig = 0

function Recovery.isActive() return api ~= nil end
local function configure(now)
    if now < nextConfig and now >= nextConfig - 500 then return end
    nextConfig = now + 500
    api:configure(Settings.combatRecovery(), Settings.enduranceReduction(),
        Settings.combatEndurance(), Settings.combatFatigue())
end
function Recovery.install()
    if installed then return end
    installed = true
    if not PZNeedsPlusAPI then
        print("[PZNeedsPlus] Java recovery unavailable; combat controls inactive")
        return
    end
    api = PZNeedsPlusAPI.getInstance()
    configure(getTimestampMs())
    Events.OnPlayerUpdate.Add(function(body)
        if body ~= getSpecificPlayer(0) then return end
        local now = getTimestampMs()
        configure(now)
        api:update(body, now)
    end)
    Events.OnGameStart.Add(function() api:reset(); nextConfig = 0; configure(getTimestampMs()) end)
end
return Recovery
