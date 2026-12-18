"""Generate original modal lute loops and short combat sounds."""
import numpy as np,subprocess
from pathlib import Path
out=Path('android/app/src/main/res/raw')
rng=np.random.default_rng(42)
rate=44100
def emit(name,x):
    stereo=np.stack([x+.14*np.roll(x,int(rate*.061)),x+.15*np.roll(x,int(rate*.084))],axis=1)
    data=(stereo/max(.01,abs(stereo).max())*26000).astype('<i2').tobytes()
    subprocess.run(['ffmpeg','-loglevel','error','-y','-f','s16le','-ar',str(rate),'-ac','2','-i','-','-c:a','libvorbis','-q:a','4',str(out/(name+'.ogg'))],input=data,check=True)
def time(length):
    return np.arange(int(rate*length))/rate
def wave(freq,t):
    return np.sin(2*np.pi*freq*t)
for battle in [False,True]:
    beat=.33 if battle else .46
    notes=[0,7,3,7,1,7,5,7,8,7,5,3,1,3,1,-2] if battle else [0,7,8,12,10,8,7,5,3,5,7,8,7,3,1,0]
    song=np.zeros(int(rate*beat*64))
    for k in range(64):
        t=time(1.7)
        f=293.66*2**((notes[k%16]+[0,-5,0,7][k//16])/12)
        signal=(wave(f,t)+.36*wave(f*2.002,t)+.18*wave(f*3,t))*np.exp(-5*t)*np.minimum(1,t*120)
        if k%4==0: signal+=wave(f/4,t)*np.exp(-2*t)*.6
        if k%(2 if battle else 4)==0:signal+=.88*wave(65+68*np.exp(-30*t),t)*np.exp(-13*t)
        if k%4==3:signal+=.13*rng.normal(size=len(t))*np.exp(-30*t)
        song[(int(rate*beat*k)+np.arange(len(t)))%len(song)]+=signal
    emit('raid' if battle else 'oasis',song+.22*np.roll(song,int(beat*rate*1.5)))
for i,name in enumerate('vanguard ranger rogue breaker brute mage healer stormcaller guardian mist cannon death collapse reward'.split()):
    t=time(.7)
    f=[430,870,1250,180,90,600,950,155,350,1370,74,225,56,660][i]
    noise=rng.normal(size=len(t))
    x=wave(f*(1+.8*np.exp(-11*t)),t)*np.exp(-9*t)
    if i in (5,6,8,9,13):
        x=sum(wave(f*j,t)*np.exp(-6*t) for j in (1,1.25,1.5))*.54
    else:
        x+=noise*np.exp(-t*(8 if i in (10,12) else 18))*.45
        if i in (1,2):x*=np.minimum(1,t*24)
    emit('s_'+name,x)
t=time(1.7)
intro=wave(73.42,t)*np.exp(-3*t)
for i,f in enumerate([293.66,440,587.33,698.46,880]):
    a=np.maximum(0,t-i*.16)
    intro+=(wave(f,a)+.28*wave(f*2.008,a))*np.minimum(1,120*a)*np.exp(-4*a)
emit('intro',intro*np.minimum(1,(1.7-t)*6))
t=time(.48)
emit('s_impact',(wave(90+120*np.exp(-18*t),t)+.38*rng.normal(size=len(t)))*np.exp(-12*t))
# Rubble impacts and falling brass, with short echo tails.
t=time(1.35)
stone=wave(45,t)*np.exp(-3*t)+rng.normal(size=len(t))*.29*np.exp(-4*t)
for delay in (.06,.17,.27,.39,.61,.8,.93):
    u=np.maximum(0,t-delay)
    stone+=(wave(rng.uniform(68,160),u)+.35*rng.normal(size=len(t)))*(u>0)*np.exp(-19*u)
emit('s_collapse',stone)
t=time(.92)
emit('s_death',(wave(275-92*t,t)+.34*wave(412-138*t,t)+.12*rng.normal(size=len(t)))*np.minimum(1,t*45)*np.exp(-5*t))
