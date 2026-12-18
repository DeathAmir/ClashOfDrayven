-- Trusted local rules. Only the numeric tuning table can be changed over HTTP.
local troops={
 cyrus={.19,.06,160,.65},shapur={.16,.06,185,.75},nader={.21,.145,142,.6},
 vanguard={.135,.052,20,.70}, ranger={.132,.12,25.5,.7},
 rogue={.225,.052,29,.43}, breaker={.138,.054,42,.76},
 brute={.092,.056,51,1.10}, mage={.130,.122,65,.72},
 healer={.128,.118,23,.66}, stormcaller={.162,.132,118,.78},
 guardian={.21,.14,150,.71}, mist={.16,.19,124,.65}
}
local defenses={
 cannon={.2,17,.95},archertower={.25,14,.72},mortar={.31,30,1.8},
 airdefense={.28,24,1.2},clancastle={.24,19,.92}
}
-- atlas row, flight seconds, splash radius, damage fraction
local strikes={nader={1,.24,.055,.3},mage={0,.36,.065,.35},guardian={1,.24,.051,.23},mist={2,.42,.06,.32},stormcaller={2,.16,.08,.42},healer={1,.32,0,0},ranger={4,.22,0,0},breaker={3,0,0,0},brute={3,0,0,0}}
local gates={vanguard=1,ranger=1,rogue=2,breaker=2,brute=3,mage=3,healer=4,stormcaller=5,guardian=6,mist=7}
-- Authoritative simulation. The Android renderer only consumes frame arrays online.
local function battle(m,commands,stats,rule)
 local min,max,round=math.min,math.max,function(x) return math.floor(x+.5) end
 local army,base,frames,missiles={},{},{},{}
 for i,u in ipairs(commands) do
  local hp=110+stats[u.id].power*6
  army[i]={x=u.x,y=u.y,id=u.id,hp=hp,cap=hp,next=0,
           stats={rule(1,u.id)},fx={rule(9,u.id)}}
 end
 for i,v in ipairs(m.base) do
  local k=v.definitionId
  local hp=rule(3,k,max(v.level,m.level))
  local fire={rule(2,k,v.level)}
  local guards={}
  if k=="hall" then
   for slot=0,2 do
    if (m.guards & (1<<slot))~=0 then
     guards[#guards+1]={radius=.22+slot*.035,power=22+slot*6,next=slot,rate=3+slot}
    end
   end
  end
  if fire[1]>0 then guards[#guards+1]={radius=fire[1],power=fire[2],next=0,rate=round(fire[3]*4)} end
  base[i]={x=.5+(v.x-v.y)*.018,y=.17+(v.x+v.y)*.0156,hp=hp,last=hp,id=k,guards=guards,frozen=0}
 end
 local function distance(a,b)
  return ((a.x-b.x)^2+(a.y-b.y)^2)^.5
 end
 local function closest(a,list)
  local best,index=10,nil
  for i,t in ipairs(list) do
   if t.hp>0 then
    local d=distance(a,t)
    if d<best then best,index=d,i end
   end
  end
  return index,best
 end
 local function hit(b,power,fx)
  b.hp=max(0,b.hp-power)
  if fx[3]>0 then
   for _,other in ipairs(base) do
    if other~=b and distance(b,other)<fx[3] then other.hp=max(0,other.hp-power*fx[4]) end
   end
  end
 end
 local dead,hall=0,0
 for tick=0,479 do
  local events,positions,hp={},{},{}
  for i=#missiles,1,-1 do
   local p=missiles[i]
   if tick>=p.due then hit(p.b,p.damage,p.fx) table.remove(missiles,i) end
  end
  for i,u in ipairs(army) do
   if u.hp>0 then
    if tick%20==0 then
     local r,heal,freeze,solar=rule(11,u.id)
     if heal>0 then
      for _,ally in ipairs(army) do
       if ally.hp>0 and distance(u,ally)<r then ally.hp=min(ally.cap,ally.hp+heal) end
      end
     end
     if freeze+solar>0 then
      for _,b in ipairs(base) do
       if b.hp>0 and distance(u,b)<r then b.hp=max(1,b.hp-solar) b.frozen=max(b.frozen,tick+freeze) end
      end
     end
    end
    local j,d=closest(u,base)
    if not j then break end
    local b=base[j]
    if d>u.stats[2]+.00001 then
     local step=min(d-u.stats[2],.25*u.stats[1]*((m.kings&4)>0 and 1.12 or 1))/d
     u.x,u.y=u.x+(b.x-u.x)*step,u.y+(b.y-u.y)*step
    elseif tick>=u.next then
     local damage=rule(10,u.id,u.stats[3],m.kings&1,m.gear and 1 or 0,b.id=="wall" and 1 or 0)
     local travel=math.ceil(u.fx[2]*4)
     if travel>0 then missiles[#missiles+1]={due=tick+travel,b=b,damage=damage,fx=u.fx}
     else hit(b,damage,u.fx) end
     u.next=tick+max(1,round(u.stats[4]*4))
     events[#events+1]={i-1,j-1,round(damage)}
    end
   end
  end
  dead=0
  for j,b in ipairs(base) do
   if b.hp<=0 then
    dead=dead+1
    if b.id=="townhall" then hall=1 end
   elseif tick>=b.frozen then
    for _,g in ipairs(b.guards) do
     if tick>=g.next then
      local i,d=closest(b,army)
      if i and d<=g.radius then
       army[i].hp=max(0,army[i].hp-g.power*((m.kings&2)>0 and .88 or 1))
       g.next=tick+g.rate
       events[#events+1]={i-1,j-1,0}
      end
     end
    end
   end
   if b.hp~=b.last then hp[#hp+1]={j-1,round(b.hp*100)/100} b.last=b.hp end
  end
  local alive=false
  for i,u in ipairs(army) do
   if u.hp>0 then alive=true end
   positions[i]={round(u.x*10000)/10000,round(u.y*10000)/10000,round(u.hp*100)/100}
  end
  frames[#frames+1]={positions,hp,events}
  if dead==#base or (not alive and #missiles==0) then break end
 end
 local d=round(100*dead/#base)
 local stars=rule(7,"",d,hall)
 local gold,elixir=rule(8,"",m.level,d,stars)
 return frames,d,stars,gold,elixir
end
local function rules(op,id,a,b,c,d)
 if op==20 then return battle(a,b,c,rules) end
 if op==12 then
  if id=="wall" then return a*12 end
  if id=="hall" or id=="clancastle" then return 1 end
  if id=="mortar" or id=="airdefense" then return a//2 end
  if id=="barracks" then return 1+a//3 end
  return 1+a//2
 elseif op==13 then return gates[id] or 1
 elseif op==14 then return 20,3200,3200,5
 elseif op==15 then return 2+a*3
 elseif op==16 then return 75,100,150,40
 end
 if op==1 then
  local t=troops[id] or troops.vanguard
  return t[1],t[2],t[3],t[4]
 elseif op==2 then
  local t=defenses[id]
  if not t then return 0,0,0 end
  local delay=t[3]-(a-1)*.015
  return t[1],t[2]*(1+(a-1)*.11),delay>.35 and delay or .35
 elseif op==3 then
  if id=="townhall" then return 950+a*45 end
  if id=="mortar" or id=="clancastle" then return 620+a*30 end
  if defenses[id] then return 470+a*24 end
  return 350+a*18
 elseif op==4 then
  local v={gold=a,elixir=b,gems=c}
  if d<0 or not v[id] or v[id]<d then return 0,a,b,c end
  v[id]=v[id]-d
  return 1,v.gold,v.elixir,v.gems
 elseif op==5 then
  a=a+d
  while b>0 and a>=b*220 do a=a-b*220 b=b+1 c=c+10 end
  return a,b,c
 elseif op==6 then
  if a>=b then return -1 end
  return (c*1.72^(a-1))//1
 elseif op==7 then
  return (a>=50 and 1 or 0)+b+(a>=100 and 1 or 0)
 elseif op==9 then
  local v=strikes[id] or {5,0,0,0}
  return v[1],v[2],v[3],v[4]
 elseif op==10 then
  -- Siege multiplier, banner and legendary bonuses
  local damage=a*(b==1 and 1.10 or 1)*(c==1 and 1.12 or 1)
  return damage*((id=="breaker" and d==1) and 3 or 1)
 elseif op==11 then
  -- Ability radius, healing pulse, freeze duration in ticks, solar damage
  if id=="healer" then return .13,32,0,0 end
  if id=="mist" then return .17,0,7,0 end
  if id=="guardian" then return .14,0,0,48 end
  return 0,0,0,0
 elseif op==8 then
  return (1200+a*130)*b//100+c*180,(1000+a*110)*b//100+c*150
 end
end

-- extensions
return rules
