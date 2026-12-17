-- Trusted local rules. Only the numeric tuning table can be changed over HTTP.
local troops={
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
local strikes={mage={0,.36,.065,.35},guardian={1,.24,.051,.23},mist={2,.42,.06,.32},stormcaller={2,.16,.08,.42},healer={1,.32,0,0},ranger={4,.22,0,0},breaker={3,0,0,0},brute={3,0,0,0}}
return function(op,id,a,b,c,d)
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
