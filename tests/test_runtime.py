from pathlib import Path
import unittest
from lupa.lua51 import LuaRuntime
ROOT=Path(__file__).resolve().parents[1]
LUA=ROOT/'common/media/lua/client'

class RuntimeTests(unittest.TestCase):
    def runtime(self, actual_settings=False):
        vm=LuaRuntime(unpack_returned_tuples=True)
        vm.globals().module_root=str(LUA)
        vm.execute('''
package.path = module_root .. '/?.lua;' .. package.path
now=10000
function getTimestampMs() return now end
function isClient() return false end
function isServer() return false end
function list(items)
 return {size=function() return #items end, get=function(_,i) return items[i+1] end}
end
Events={}
for _,name in ipairs({'OnGameStart','OnPlayerUpdate','OnTick','OnZombieUpdate'}) do
 local listeners={}
 Events[name]={listeners=listeners,Add=function(fn) table.insert(listeners,fn) end}
end
function fire(name,...)
 for _,fn in ipairs(Events[name].listeners) do fn(...) end
end
config={}
settings=setmetatable({}, {__index=function(_,key)
 return function() if config[key]~=nil then return config[key] end; return false end
end})
settings.traversalMode=function(key) return config[key] or 'inherit' end
settings.traversalEnabled=function() return config.master~=false end
settings.npcRopes=function() return config.ropes==true end
settings.carryWeightMultiplier=function() return config.carry or 1 end
settings.enduranceFactor=function() return config.factor or 0 end
settings.animationSpeed=function() return 1 end
settings.materialWeightFactor=function() return config.woodFactor or 1 end
CharacterStat={ENDURANCE={getMaximumValue=function() return 1 end},THIRST='thirst',HUNGER='hunger'}
function getSpecificPlayer() return player end
function getCell() return cell end
function body(value)
 local b={value=value,weight=10,data={}}
 b.getStats=function(self) return {get=function() return self.value end,set=function(_,_,v) self.value=v end} end
 b.getModData=function(self) return self.data end
 b.getMaxWeight=function(self) return self.weight end
 b.setMaxWeight=function(self,v) self.weight=v end
 b.isDead=function() return false end
 return b
end
''')
        if actual_settings:
            vm.execute('''
options={}
page={getOption=function(_,key) return options[key] end}
function page:addTickBox(key,label,value)
 local o={value=value};o.getValue=function(self) return self.value end;options[key]=o;return o
end
function page:addComboBox(key)
 local o={selected=1,n=0};options[key]=o
 o.addItem=function(self,label,default) self.n=self.n+1;if default then self.selected=self.n end end
 o.getValue=function(self) return self.selected end
 return o
end
function page:addSlider(key,label,minimum,maximum,step,value)
 local o={value=value,min=minimum,max=maximum,step=step};options[key]=o
 o.getValue=function(self) return self.value end
 return o
end
PZAPI={ModOptions={getOptions=function() return page end}}
package.preload['PZAPI/ModOptions']=function() return PZAPI.ModOptions end
function getText(key) return key end
settings=require 'PZNeedsPlus/Settings'
''')
        else:
            vm.execute("package.loaded['PZNeedsPlus/Settings']=settings")
        return vm

    def test_native_one_based_combo_indices_and_defaults(self):
        vm=self.runtime(True)
        vm.execute('''
assert(settings.materialWeightReduction()==20)
assert(settings.enduranceReduction()==20)
assert(settings.carryWeightMultiplier()==1)
assert(settings.animationSpeed()==1)
assert(settings.combatEndurance()==20 and settings.combatFatigue()==0)
options.combatFatigue.value=95;assert(settings.combatFatigue()==90)
options.combatEndurance.value=-10;assert(settings.combatEndurance()==0)
assert(options.combatFatigue.min==0 and options.combatFatigue.max==90)
for i,v in ipairs({0,20,50,100}) do
 options.materialWeightReduction.selected=i
 options.enduranceReduction.selected=i
 assert(settings.materialWeightReduction()==v)
 assert(settings.enduranceReduction()==v)
end
for i,v in ipairs({1,2,3,7}) do options.carryWeight.selected=i;assert(settings.carryWeightMultiplier()==v) end
for i,v in ipairs({0,1,2}) do options.animationSpeed.selected=i;assert(settings.animationSpeed()==v) end
for i,v in ipairs({'inherit','allow','deny'}) do options.npcLadders.selected=i;assert(settings.traversalMode('npcLadders')==v) end
options.carryWeight.selected=99;assert(settings.carryWeightMultiplier()==1)
''')

    def test_endurance_tracks_restored_value_and_not_list_slots(self):
        vm=self.runtime()
        vm.execute('''
config.factor=0.5
player=body(1);a=body(1);b=body(0.3)
items={a,b};cell={getSurvivorList=function() return list(items) end,
 getRemoteSurvivorList=function() return list({a}) end}
local mod=require 'PZNeedsPlus/StaminaWeight';mod.install()
fire('OnPlayerUpdate')
a.value=0.8;now=now+1000;fire('OnPlayerUpdate');assert(math.abs(a.value-0.9)<1e-8)
a.value=0.7;items={b,a};now=now+1000;fire('OnPlayerUpdate')
assert(math.abs(a.value-0.8)<1e-8)
assert(b.value==0.3)
config.carry=2;now=now+1000;fire('OnPlayerUpdate');assert(a.weight==20)
config.factor=0;config.carry=1;now=now+1000;fire('OnPlayerUpdate');assert(a.weight==10)
''')

    def test_installations_are_idempotent(self):
        vm=self.runtime()
        vm.execute('''
for _,name in ipairs({'Care','Weapons','WoodWeight','StaminaWeight','Traversal'}) do
 local mod=require('PZNeedsPlus/'..name);mod.install()
 local n=#Events.OnPlayerUpdate.listeners;local t=#Events.OnTick.listeners;local z=#Events.OnZombieUpdate.listeners
 mod.install();assert(n==#Events.OnPlayerUpdate.listeners and t==#Events.OnTick.listeners and z==#Events.OnZombieUpdate.listeners)
end
''')

    def test_wood_scan_has_global_budget_and_does_not_match_catalog(self):
        vm=self.runtime()
        vm.execute('''
config.woodFactor=0
reads=0
function item(kind)
 local i={weight=1,data={}}
 i.getFullType=function() reads=reads+1;return 'Base.'..kind end
 i.getType=function() return kind end
 i.getModData=function(self) return self.data end
 i.getActualWeight=function(self) return self.weight end
 i.setActualWeight=function(self,w) self.weight=w end
 i.hasTag=function() return false end
 i.IsInventoryContainer=function() return false end
 return i
end
local catalog=item('Catalog');local log=item('Log');local items={catalog,log}
for i=3,1000 do items[i]=item('Stone') end
player=body(1);player.getInventory=function() return {getItems=function() return list(items) end} end
local mod=require 'PZNeedsPlus/WoodWeight';mod.install()
now=20000;fire('OnPlayerUpdate')
assert(reads==400);assert(catalog.weight==1);assert(log.weight==0)
config.woodFactor=1;now=40000;fire('OnPlayerUpdate');assert(log.weight==1)
''')

    def test_wood_tag_is_typed_and_optional(self):
        vm=self.runtime()
        vm.execute('''
config.woodFactor=0.25
local logTag={}
ItemTag={LOG=logTag}
local typedCalls,invalidCalls=0,0
local function item(kind, tagged)
 local i={weight=4,data={}}
 i.getFullType=function() return 'Base.'..kind end
 i.getType=function() return kind end
 i.getModData=function(self) return self.data end
 i.getActualWeight=function(self) return self.weight end
 i.setActualWeight=function(self,w) self.weight=w end
 i.hasTag=function(_,tag)
  if tag~=logTag then invalidCalls=invalidCalls+1;error('hasTag requires ItemTag') end
  typedCalls=typedCalls+1
  return tagged
 end
 i.IsInventoryContainer=function() return false end
 return i
end
local log,plank,hammer,tagged=item('Log',false),item('Plank',false),item('Hammer',false),item('ModdedTimber',true)
local items={log,plank,hammer,tagged}
player=body(1)
player.getInventory=function() return {getItems=function() return list(items) end} end
local mod=require 'PZNeedsPlus/WoodWeight';mod.install()
now=20000;fire('OnPlayerUpdate')
assert(invalidCalls==0 and typedCalls==2, 'expected typed ItemTag and no string calls')
assert(log.weight==1 and plank.weight==1 and tagged.weight==1 and hammer.weight==4)
for _, legacy in ipairs({{}, false}) do
 ItemTag=legacy
 local oldLog,oldPlank,oldHammer,oldTagged=item('Log',false),item('Plank',false),item('Hammer',false),item('ModdedTimber',true)
 items={oldLog,oldPlank,oldHammer,oldTagged}
 now=now+20000;fire('OnPlayerUpdate')
 assert(invalidCalls==0 and typedCalls==2, 'no tag lookup without an exposed log tag')
 assert(oldLog.weight==1 and oldPlank.weight==1 and oldHammer.weight==4 and oldTagged.weight==4)
end
''')

    def test_crawl_modes_exclude_alife_and_restore_defaults(self):
        vm=self.runtime()
        vm.execute('''
function zombie(value,id)
 local b=body(1);b.crawl=value;b.id=id;b.writes=0
 b.getID=function(self) return self.id end
 b.isCanCrawlUnderVehicle=function(self) return self.crawl end
 b.setCanCrawlUnderVehicle=function(self,value) self.crawl=value;self.writes=self.writes+1 end
 return b
end
ProjectALife={Executor={byShell={}},Options={flag=function(name,source) return source and source[name] or false end},
 Experiments={enabled=function(name) return name=='other' end}}
local mod=require 'PZNeedsPlus/Traversal';mod.install()
local z=zombie(false,1);local n=zombie(false,2);n.data.ProjectALifeOwned=true
local e=zombie(false,3);ProjectALife.Executor.byShell[e]='npc'
config.zombieVehicleCrawl='allow';config.npcLadders='allow';now=now+500;fire('OnTick')
fire('OnZombieUpdate',z);fire('OnZombieUpdate',n);fire('OnZombieUpdate',e)
assert(z.crawl and not n.crawl and not e.crawl)
assert(ProjectALife.Options.flag('NPC_Ladders'))
assert(ProjectALife.Experiments.enabled('npc_ladders'))
assert(ProjectALife.Experiments.enabled('other'))
assert(not ProjectALife.Options.flag('NPC_Ladders',{NPC_Ladders=false}))
config.zombieVehicleCrawl='deny';config.npcLadders='deny';now=now+500;fire('OnTick');fire('OnZombieUpdate',z)
assert(not z.crawl and not ProjectALife.Experiments.enabled('npc_ladders'))
config.zombieVehicleCrawl='inherit';config.npcLadders='inherit';now=now+500;fire('OnTick');fire('OnZombieUpdate',z)
assert(not z.crawl and not ProjectALife.Options.flag('NPC_Ladders'))
assert(z.writes==2)
''')

    def test_crawl_does_not_restore_snapshot_onto_reused_body(self):
        vm=self.runtime()
        vm.execute('''
local z=body(1);z.crawl=false;z.id=1
z.getID=function(self) return self.id end
z.isCanCrawlUnderVehicle=function(self) return self.crawl end
z.setCanCrawlUnderVehicle=function(self,v) self.crawl=v end
local mod=require 'PZNeedsPlus/Traversal';mod.install()
config.zombieVehicleCrawl='allow';now=now+500;fire('OnTick');fire('OnZombieUpdate',z);assert(z.crawl)
z.id=2;z.crawl=true;config.zombieVehicleCrawl='inherit';now=now+500;fire('OnTick');fire('OnZombieUpdate',z);assert(z.crawl)
''')

    def test_no_client_authority_in_multiplayer(self):
        vm=self.runtime()
        vm.execute('''
function isClient() return true end
local mod=require 'PZNeedsPlus/Traversal';mod.install()
assert(#Events.OnZombieUpdate.listeners==0 and #Events.OnTick.listeners==0)
''')

    def care_runtime(self):
        vm=self.runtime()
        vm.execute('''
queued={};items={}
inventory={getItems=function() return list(items) end}
ISTimedActionQueue={add=function(action) table.insert(queued,action) end}
ISEatFoodAction={new=function(_,who,item) return {kind='eat',item=item} end}
ISDrinkFluidAction={new=function(_,who,item) return {kind='drink',item=item} end}
ISApplyBandage={new=function(_,who,other,item) return {kind='bandage',item=item} end}
function instanceof(item,cls) return cls=='Food' and item.food==true end
function item(kind)
 local i={kind=kind}
 i.getType=function(self) return self.kind end
 i.getFullType=function(self) return 'Base.'..self.kind end
 i.getContainer=function() return inventory end
 i.IsInventoryContainer=function() return false end
 i.getBandagePower=function(self) return self.bandage and 1 or 0 end
 i.isCanBandage=function(self) return self.bandage==true end
 i.isInfected=function() return false end
 i.getHungerChange=function() return -0.3 end
 i.isRotten=function() return false end;i.isBurnt=function() return false end
 i.isPoison=function(self) return self.poison==true end
 i.isFrozen=function(self) return self.frozen==true end
 i.isbDangerousUncooked=function(self) return self.raw==true end
 i.isCooked=function() return false end
 i.isWaterSource=function(self) return self.water==true end
 i.getFluidContainer=function(self) return self.fluid end
 return i
end
part={bandaged=function() return false end,bleeding=function() return true end,
 HasInjury=function() return true end,getPain=function() return 0 end}
player=body(0.5)
player.getInventory=function() return inventory end
player.getBodyDamage=function() return {getBodyParts=function() return list({part}) end} end
player.hasTimedActions=function() return false end;player.isSprinting=function() return false end
player.isDraggingCorpse=function() return false end;player.isAttacking=function() return false end
player.isTargetedByZombie=function() return false end
local mod=require 'PZNeedsPlus/Care';mod.install()
''')
        return vm

    def test_care_rejects_unsafe_food_and_missing_bandage_does_not_starve_player(self):
        vm=self.care_runtime()
        vm.execute('''
config.autoEat=true;config.autoHeal=true
local poisoned=item('Poison');poisoned.food=true;poisoned.poison=true
local raw=item('RawChicken');raw.food=true;raw.raw=true
local frozen=item('Frozen');frozen.food=true;frozen.frozen=true
local safe=item('Apple');safe.food=true
items={poisoned,raw,frozen,safe};fire('OnPlayerUpdate')
assert(#queued==1 and queued[1].kind=='eat' and queued[1].item==safe)
''')

    def test_care_prefers_clean_bandage_without_typeof_java_class(self):
        vm=self.care_runtime()
        vm.execute('''
config.autoHeal=true
local dirty=item('BandageDirty');dirty.bandage=true
local clean=item('Bandage');clean.bandage=true
items={dirty,clean};fire('OnPlayerUpdate')
assert(#queued==1 and queued[1].kind=='bandage' and queued[1].item==clean)
''')

    def test_drink_requires_safe_fluid_container(self):
        vm=self.care_runtime()
        vm.execute('''
config.autoDrink=true
function fluid(tainted,poison) return {getAmount=function() return 1 end,
 isTainted=function() return tainted end,isPoisonous=function() return poison end} end
local old=item('OldWater');old.water=true
local dirty=item('DirtyWater');dirty.water=true;dirty.fluid=fluid(true,false)
local poison=item('PoisonWater');poison.water=true;poison.fluid=fluid(false,true)
local safe=item('CleanWater');safe.water=true;safe.fluid=fluid(false,false)
items={old,dirty,poison,safe};fire('OnPlayerUpdate')
assert(#queued==1 and queued[1].kind=='drink' and queued[1].item==safe)
''')

    def test_secondary_weapon_repairs_with_empty_primary_hand(self):
        vm=self.runtime()
        vm.execute('''
config.infiniteDurability=true;player=body(1)
local w={condition=1,IsWeapon=function() return true end,getConditionMax=function() return 10 end,
 setConditionNoSound=function(self,v) self.condition=v end}
player.getPrimaryHandItem=function() return nil end
player.getSecondaryHandItem=function() return w end
local mod=require 'PZNeedsPlus/Weapons';mod.install();fire('OnPlayerUpdate')
assert(w.condition==10)
''')

    def test_java_recovery_bridge_skips_legacy_player_endurance(self):
        vm=self.runtime()
        vm.execute('''
config.factor=0.5;player=body(1)
cell={getSurvivorList=function() return list({}) end,getRemoteSurvivorList=function() return list({}) end}
core={updates=0,resets=0,configure=function() end,
 update=function(self) self.updates=self.updates+1 end,
 reset=function(self) self.resets=self.resets+1 end}
PZNeedsPlusAPI={getInstance=function() return core end}
local old=require 'PZNeedsPlus/StaminaWeight';old.install()
local java=require 'PZNeedsPlus/Recovery';java.install()
fire('OnPlayerUpdate',player);player.value=0.8;now=now+1000;fire('OnPlayerUpdate',player)
assert(player.value==0.8 and core.updates==2)
java.install();fire('OnGameStart');assert(core.resets==1)
''')

    def test_master_off_restores_flags_and_original_alife_functions(self):
        vm=self.runtime()
        vm.execute('''
local oldFlag=function() return false end
local oldExperiment=function() return false end
ProjectALife={Options={flag=oldFlag},Experiments={enabled=oldExperiment}}
local z=body(1);z.crawl=false
z.getID=function() return 7 end
z.isCanCrawlUnderVehicle=function(self) return self.crawl end
z.setCanCrawlUnderVehicle=function(self,v) self.crawl=v end
config.zombieVehicleCrawl='allow';config.npcLadders='allow';config.autoEat=true
local mod=require 'PZNeedsPlus/Traversal';mod.install();fire('OnZombieUpdate',z)
assert(z.crawl and ProjectALife.Options.flag('NPC_Ladders'))
config.master=false;now=now+500;fire('OnTick')
assert(not z.crawl) -- restored even without another zombie update
assert(ProjectALife.Options.flag==oldFlag and ProjectALife.Experiments.enabled==oldExperiment)
assert(config.autoEat==true)
config.master=true;now=now+500;fire('OnTick');fire('OnZombieUpdate',z)
assert(z.crawl and ProjectALife.Options.flag('NPC_Ladders'))
''')

    def test_master_off_does_not_overwrite_other_mod_hook(self):
        vm=self.runtime()
        vm.execute('''
ProjectALife={Options={flag=function() return false end},Experiments={enabled=function() return false end}}
config.npcLadders='allow'
local mod=require 'PZNeedsPlus/Traversal';mod.install()
local foreign=function() return 'foreign' end
ProjectALife.Options.flag=foreign
config.master=false;now=now+500;fire('OnTick')
assert(ProjectALife.Options.flag==foreign)
''')

    def test_rope_hook_uses_one_action_and_recovers_original_on_disable(self):
        vm=self.runtime()
        vm.execute('''
local baseCalls,recovered,cancelled=0,0,0
local nativeComplete=function() baseCalls=baseCalls+1;return false end
local nativeRecover=function() recovered=recovered+1;return true end
local original=function() return {status='running',operationId='move:1',timeoutMs=12000,
 isComplete=nativeComplete,cancel=function() cancelled=cancelled+1 end,recover=nativeRecover} end
local movement={begin=original,setPathActive=function() end,setPace=function() end}
ProjectALife={Movement=movement,ActionLedger={fail=function() error('unexpected failure') end}}
player=body(1);player.x=0;player.y=0;player.z=0;player.data.ProjectALifeOwned=true
player.getX=function(self) return self.x end;player.getY=function(self) return self.y end
player.getZ=function(self) return self.z end
local core={begins=0,cancels=0,npcRopeActive=function() return false end,
 npcRopeActiveCount=function() return 0 end,
 npcRopeRouteBegin=function(self) self.begins=self.begins+1;return true end,
 npcRopeRouteStep=function() return 1 end,npcRopeRouteMoving=function() return false end,
 npcRopeRouteCancel=function(self) self.cancels=self.cancels+1 end}
PZNeedsPlusAPI={getInstance=function() return core end}
local mod=require 'PZNeedsPlus/RopeRouting';mod.configure(true)
local action=movement.begin({uid='a',generation=1},player,{x=10,y=0,z=0},{})
assert(not action.isComplete());now=now+2600;assert(not action.isComplete())
assert(core.begins==1)
mod.configure(false);assert(movement.begin==original)
assert(not action.isComplete())
assert(core.cancels==1 and recovered==1 and action.isComplete==nativeComplete)
assert(action.status=='running')
''')

    def test_disabled_rope_hook_waits_for_airborne_body_before_releasing_guard(self):
        vm=self.runtime()
        vm.execute('''
local original=function() return 'original' end
ProjectALife={Movement={begin=original}}
local core={active=false,npcRopeRouteBegin=function() end,
 npcRopeActiveCount=function(self) return self.active and 1 or 0 end,
 npcRopeActive=function(self) return self.active end}
PZNeedsPlusAPI={getInstance=function() return core end}
local mod=require 'PZNeedsPlus/RopeRouting';mod.configure(true)
local hooked=ProjectALife.Movement.begin;core.active=true
mod.configure(false);assert(ProjectALife.Movement.begin==hooked)
local value,reason=ProjectALife.Movement.begin({},body(1),{},{})
assert(value==nil and reason=='rope_transition_finishing')
core.active=false;mod.configure(false);assert(ProjectALife.Movement.begin==original)
''')

    def test_all_lua_files_parse(self):
        vm=self.runtime()
        for path in LUA.rglob('*.lua'):
            vm.execute('assert(loadstring(...))',path.read_text())

if __name__=='__main__':unittest.main()
