-- One guarded A-Life API hook; phase/portal decisions and native movement live in Java.
local Routing = {}
local enabled = false
local owner, original, wrapper
local active = setmetatable({}, {__mode='k'})

local function api()
    return PZNeedsPlusAPI and PZNeedsPlusAPI.getInstance() or nil
end
local function ours(body)
    local a = ProjectALife
    if not a then return false end
    if a.Executor and a.Executor.byShell and a.Executor.byShell[body] then return true end
    local d = body:getModData()
    return d and (d.ProjectALifeOwned == true or d.ProjectALifeActor == true)
end
local function attach(action, actor, body, target, options, movement, core)
    if not action or action.status ~= 'running' or active[action] then return action end
    active[action] = true
    local complete, cancel, recover = action.isComplete, action.cancel, action.recover
    local now = getTimestampMs()
    local px, py, pz = body:getX(), body:getY(), body:getZ()
    local progress = now
    local routed, aborting = false, false
    local nextDoors, moving = 0, nil
    local function originalMode()
        action.isComplete, action.cancel, action.recover = complete, cancel, recover
        active[action] = nil
    end
    local function resume()
        originalMode()
        if recover and recover(action) == true then
            action.deadlineAtMs = getTimestampMs() + (action.timeoutMs or 12000)
            return true
        end
        ProjectALife.ActionLedger.fail(action.operationId, 'rope_original_path_refused')
        return false
    end
    action.cancel = function(...)
        if routed then core:npcRopeRouteCancel(body) end
        if not core:npcRopeActive(body) then return cancel(...) end
        -- The native motor finishes its safe landing after the action is cancelled.
        return true
    end
    action.recover = function(...)
        if routed then
            core:npcRopeRouteCancel(body)
            if core:npcRopeActive(body) then aborting=true;return true end
            return resume()
        end
        return recover(...)
    end
    action.isComplete = function(...)
        local at = getTimestampMs()
        if routed then
            if not enabled or aborting then
                if not aborting then core:npcRopeRouteCancel(body);aborting=true end
                if core:npcRopeActive(body) then return false end
                resume();return false
            end
            local status = core:npcRopeRouteStep(body, at)
            if status == 2 then originalMode();movement.setPathActive(body, false);return true end
            if status < 0 then
                originalMode();movement.setPathActive(body, false)
                ProjectALife.ActionLedger.fail(action.operationId, 'rope_route_failed')
                return false
            end
            local walking = core:npcRopeRouteMoving(body)
            if moving ~= walking then
                moving=walking;movement.setPathActive(body, walking)
                if walking then movement.setPace(body, options.pace or 'walk') end
            end
            if walking and at >= nextDoors then
                nextDoors=at+250
                local t={x=core:npcRopeRouteTargetX(body),y=core:npcRopeRouteTargetY(body),z=core:npcRopeRouteTargetZ(body)}
                if movement.adminDestination then
                    local allowed=movement.adminDestination(actor,body,t)
                    if not allowed or math.abs(allowed.x-t.x)>.1 or math.abs(allowed.y-t.y)>.1 or math.abs(allowed.z-t.z)>.1 then
                        core:npcRopeRouteCancel(body);aborting=true;return false
                    end
                end
                if movement.legSafe and movement.legSafe(body,t)==false then
                    core:npcRopeRouteCancel(body);aborting=true;return false
                end
                local traversal=ProjectALife.ObstacleTraversal
                if traversal and traversal.try then traversal.try(body,t,options.doorsOnly,true) end
            end
            return false
        end
        if enabled and at >= progress then
            local x,y,z=body:getX(),body:getY(),body:getZ()
            local dx,dy,dz=x-px,y-py,z-pz
            if dx*dx+dy*dy+dz*dz>.04 then px,py,pz,progress=x,y,z,at end
            if at-progress >= 2500 then
                -- This replaces only this stalled body's request, never sends probe jobs.
                local goal=target
                if movement.adminDestination then goal=movement.adminDestination(actor,body,target) end
                if goal and movement.safeDestination then goal=movement.safeDestination(actor,body,goal) end
                if goal and movement.standableGoal then goal=movement.standableGoal(goal) end
                if goal and core:npcRopeRouteBegin(body,goal.x,goal.y,goal.z,at) then
                    routed=true;action.deadlineAtMs=at+120000
                    movement.setPathActive(body,true);movement.setPace(body,options.pace or 'walk')
                    return false
                end
                progress=at
            end
        end
        return complete(...)
    end
    return action
end

function Routing.configure(on)
    enabled=on==true
    local a=ProjectALife
    local movement=a and a.Movement
    local core=api()
    if not enabled then
        -- Keep a busy guard only until an already airborne body lands.
        if owner and wrapper and owner.begin==wrapper and (not core or core:npcRopeActiveCount()==0) then
            owner.begin=original;owner,original,wrapper=nil,nil,nil
        end
        return
    end
    if owner or not movement or type(movement.begin)~='function' or not core or not core.npcRopeRouteBegin then return end
    owner,original=movement,movement.begin
    wrapper=function(actor,body,target,options)
        if body and core:npcRopeActive(body) then return nil,'rope_transition_finishing' end
        local action,reason=original(actor,body,target,options)
        if not enabled or not body or not target or not ours(body) then return action,reason end
        options=options or {}
        if options.doorsOnly==true or movement.noClimb and movement.noClimb(actor) then return action,reason end
        return attach(action,actor,body,target,options,movement,core),reason
    end
    movement.begin=wrapper
end
return Routing
