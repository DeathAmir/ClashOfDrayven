package ir.irautox.clashofdrayven;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import org.json.*;
import java.util.*;

final class BattleView extends View {
    interface Listener{void finishBattle(int gold,int elixir,int stars,int destruction);}
    private static final long DURATION_MS=120000L;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final PackManager packs;private final GameModel model;private final Listener listener;private final String playerName;private final ArrayList<Enemy>enemies=new ArrayList<>();private final ArrayList<Fighter>fighters=new ArrayList<>();private final ArrayList<Card>cards=new ArrayList<>();private final Typeface dry;
    private String selected;private long started=System.currentTimeMillis(),lastFrame=System.nanoTime();private boolean ended=false,townHallDown=false,rewardApplied=false;private final RectF returnButton=new RectF();private int finalStars,finalDestruction,finalGold,finalElixir;
    BattleView(Context c,GameModel m,PackManager p,String n,Listener l){this(c,m,p,n,null,l);}
    BattleView(Context context,GameModel model,PackManager packs,String playerName,JSONObject match,Listener listener){super(context);this.model=model;demon=match!=null&&match.optInt("stage")>0;guards=match==null?0:match.optInt("guards");skin=match==null?0:match.optInt("skin");this.packs=packs;this.playerName=playerName==null?"فرمانده":playerName;this.listener=listener;this.dry=packs.font();setLayoutDirection(View.LAYOUT_DIRECTION_RTL);if(!createFromMatch(match))createEnemyBase();Collections.sort(enemies,(a,b)->Float.compare(a.y,b.y));setFocusable(true);}
    private boolean createFromMatch(JSONObject match){try{if(match==null)return false;JSONObject defender=match.optJSONObject("defender");JSONObject state=defender==null?null:defender.optJSONObject("state");JSONArray bs=state==null?null:state.optJSONArray("buildings");if(bs==null||bs.length()==0)return false;for(int i=0;i<bs.length()&&i<400;i++){JSONObject b=bs.getJSONObject(i);String id=b.optString("definitionId","townhall");int x=b.optInt("x",9),y=b.optInt("y",9),level=Math.max(1,b.optInt("level",1));float nx=.50f+(x-y)*.018f,ny=.17f+(x+y)*.0156f;enemies.add(new Enemy(id,nx,ny,level,NativeBridge.enemyHp(id,Math.max(model.level,level))));}return!enemies.isEmpty();}catch(Exception ex){enemies.clear();return false;}}
    private void createEnemyBase(){String[]ids={"townhall","cannon","archertower","goldmine","elixircollector","mortar","goldstorage","elixirstorage","barracks","armycamp","clancastle","airdefense"};float[][]pos={{.50f,.42f},{.29f,.33f},{.70f,.31f},{.37f,.56f},{.64f,.58f},{.50f,.25f},{.22f,.49f},{.78f,.49f},{.41f,.28f},{.59f,.29f},{.50f,.58f},{.76f,.28f}};for(int i=0;i<ids.length;i++)enemies.add(new Enemy(ids[i],pos[i][0],pos[i][1],Math.max(1,model.level/3),NativeBridge.enemyHp(ids[i],model.level)));}
    @Override protected void onDraw(Canvas c){super.onDraw(c);c.scale(densityScale(),densityScale());long n=System.nanoTime();float dt=Math.min(.05f,(n-lastFrame)/1_000_000_000f);lastFrame=n;if(!ended){if(model.online)playback(dt);else update(dt);}int w=logicalWidth(),h=logicalHeight();drawField(c,w,h);drawEnemies(c,w,h);drawFighters(c,w,h);drawShots(c,w,h);drawHits(c,w,h);drawTop(c,w,h);drawTroopBar(c,w,h);if(ended)drawResult(c,w,h);else{
        drawAbilities(c,w,h);
        if(model.online&&response==null){
            send.set(w-236,h*.68f,w-24,h*.80f);
            p.setColor(0xff146953);c.drawRoundRect(send,14,14,p);
            text(c,busy?"در انتظار سرور":fighters.isEmpty()?"بازگشت":"آغاز حمله • "+fighters.size(),send.centerX(),send.centerY()+6,18,Color.WHITE,Paint.Align.CENTER);
        }
        postInvalidateOnAnimation();
    }}
    private final RectF[] abilities={new RectF(),new RectF(),new RectF()};
    private final String[] abilityNames={"ضربهٔ کوروش","درمان شاپور","تیر نادر"};
    private void drawAbilities(Canvas c,int w,int h){
        for(int i=0;i<3;i++)abilities[i].setEmpty();
        if(busy||response!=null)return;
        for(Fighter f:fighters){
            int i=Arrays.asList(GameModel.royals).indexOf(f.id);
            if(i<0||f.dead)continue;
            RectF r=abilities[i];r.set(16,100+i*55,198,147+i*55);
            p.setColor(f.ability?0xff25604d:0xff9a5b18);c.drawRoundRect(r,12,12,p);
            text(c,f.ability?(model.online?"آمادهٔ اجرا":"استفاده شد"):abilityNames[i],r.centerX(),r.centerY()+6,15,Color.WHITE,Paint.Align.CENTER);
        }
    }
    private boolean skillTap(float x,float y){
        for(int i=0;i<3;i++)if(abilities[i].contains(x,y)){
            for(Fighter f:fighters)if(f.id.equals(GameModel.royals[i])&&!f.dead&&!f.ability){
                f.ability=true;sound("reward");
                if(model.online)return true;
                double[] effect=NativeBridge.skill(f.id,model.ranks.getOrDefault(f.id,1));
                if(effect[1]>0)for(Fighter ally:fighters)if(!ally.dead)ally.hp=Math.min(ally.maxHp,ally.hp+(float)effect[1]);
                Enemy nearest=null;double best=10;
                for(Enemy e:enemies)if(!e.dead){
                    double distance=Math.hypot(e.x-f.x,e.y-f.y);
                    if(distance<best){nearest=e;best=distance;}
                    if(effect[2]>0&&e.defense!=null&&e.defense[0]>0)e.hp=Math.max(0,e.hp-(float)effect[2]);
                }
                if(nearest!=null)nearest.hp=Math.max(0,nearest.hp-(float)effect[0]);
                f.pulse=.55f;
            }
            return true;
        }
        return false;
    }
    private float[] unitRows=new float[0],targetRows=new float[0];
    private boolean demon;
    private int skin,frame,guards;
    private final ColorFilter[] tint={null,new LightingColorFilter(0xffbfdfff,0x00001020),new LightingColorFilter(0xffffb699,0x00200800)};
    private final RectF send=new RectF();
    private boolean busy;
    private JSONObject response;
    private float elapsed;
    void play(JSONObject result){response=result;started=System.currentTimeMillis();}
    private void playback(float dt){
        if(response==null)return;
        advanceHits(dt);
        for(int i=shots.size()-1;i>=0;i--){
            Shot shot=shots.get(i);shot.age+=dt;if(shot.age>=shot.flight)shots.remove(i);
        }
        for(Fighter f:fighters){f.strike=Math.max(0,f.strike-dt);if(f.dead)f.age+=dt;}
        for(Enemy e:enemies)if(e.dead)e.age+=dt;
        JSONArray frames=response.optJSONArray("frames");
        elapsed+=dt;
        if(frame>=frames.length()){
            if(elapsed<.72f)return;
            finalGold=response.optInt("gold");finalElixir=response.optInt("elixir");
            finalStars=response.optInt("stars");finalDestruction=response.optInt("destruction");
            ended=rewardApplied=true;return;
        }
        JSONArray sample=frames.optJSONArray(frame);
        JSONArray positions=sample.optJSONArray(0);
        for(int i=0;i<positions.length();i++){
            JSONArray v=positions.optJSONArray(i);
            Fighter f=fighters.get(i);
            float x=(float)v.optDouble(0),y=(float)v.optDouble(1);
            float t=Math.min(1,dt/Math.max(.001f,.25f-elapsed+dt));
            if(x!=f.x)f.dir=x<f.x?'l':'r';
            f.x+=(x-f.x)*t;f.y+=(y-f.y)*t;
            f.hp=(float)v.optDouble(2);
            if(f.hp<=0&&!f.dead){f.dead=true;f.age=0;sound("death");}
        }
        if(elapsed<.25f)return;
        elapsed-=.25f;frame++;
        JSONArray actions=sample.optJSONArray(2);
        for(int i=0;i<actions.length();i++){
            JSONArray event=actions.optJSONArray(i);
            Fighter f=fighters.get(event.optInt(0));Enemy e=enemies.get(event.optInt(1));
            int damage=event.optInt(2);
            if(damage==0){shots.add(new Shot(e,f,0));sound("cannon");}
            else{f.strike=.32f;f.tx=e.x;f.ty=e.y;hits.add(new Hit(f,e,damage));sound(f.id);}
        }
        JSONArray changes=sample.optJSONArray(1);
        for(int i=0;i<changes.length();i++){
            JSONArray v=changes.optJSONArray(i);Enemy e=enemies.get(v.optInt(0));
            e.hp=(float)v.optDouble(1);
            if(e.hp<=0&&!e.dead){e.dead=true;if(e.id.equals("townhall"))townHallDown=true;sound("collapse");}
        }
    }
    private float victoryDelay;
    private void sound(String key){((MainActivity)getContext()).sounds.hit(key);}
    private void update(float dt){
        if(System.currentTimeMillis()-started>=DURATION_MS){endBattle();return;}
        int n=fighters.size(),m=enemies.size();
        if(n==0)return;
        advanceHits(dt);
        if(unitRows.length<n*14)unitRows=new float[n*14];
        if(targetRows.length<m*9)targetRows=new float[m*9];
        for(int i=0;i<n;i++){
            Fighter f=fighters.get(i);
            GameCatalog.UnitSpec u=GameCatalog.unit(f.id);
            int k=i*14;
            unitRows[k]=f.x;unitRows[k+1]=f.y;unitRows[k+2]=f.dead?0:f.hp;unitRows[k+3]=f.maxHp;
            unitRows[k+4]=u.speed;unitRows[k+5]=u.range;unitRows[k+6]=u.damage*(1+.08f*(model.ranks.getOrDefault(f.id,1)-1));unitRows[k+7]=u.delay;
            unitRows[k+8]=f.cooldown;
            unitRows[k+9]=f.id.equals("healer")?1:f.id.equals("mist")?2:f.id.equals("guardian")?3:f.id.equals("breaker")?4:0;
            unitRows[k+10]=f.skillTimer;unitRows[k+11]=f.pulse;
        }
        for(int i=0;i<m;i++){
            Enemy e=enemies.get(i);int k=i*9;
            targetRows[k]=e.x;targetRows[k+1]=e.y;targetRows[k+2]=e.hp;targetRows[k+3]=e.id.equals("wall")?1:0;
            System.arraycopy(e.defense,0,targetRows,k+4,3);
            targetRows[k+7]=e.cooldown;
        }
        NativeBridge.simulate(unitRows,n,targetRows,m,dt,model.kings);
        boolean buildingsLeft=false;
        for(int i=0;i<m;i++){
            Enemy e=enemies.get(i);int k=i*9;
            if(e.dead){e.age+=dt;continue;}
            e.hp=targetRows[k+2];e.cooldown=targetRows[k+7];
            if(e.hp<=0){
                e.dead=true;
                if(e.id.equals("townhall"))townHallDown=true;
                sound("collapse");continue;
            }
            buildingsLeft=true;
            int shot=(int)targetRows[k+8];
            if(shot>=0){shots.add(new Shot(e,fighters.get(shot),targetRows[k+5]));sound("cannon");}
        }
        for(int i=0;i<n;i++){
            Fighter f=fighters.get(i);int k=i*14;
            if(f.dead){f.age+=dt;continue;}
            f.x=unitRows[k];f.y=unitRows[k+1];f.hp=unitRows[k+2];f.cooldown=unitRows[k+8];
            f.skillTimer=unitRows[k+10];f.pulse=unitRows[k+11];
            f.strike=Math.max(0,f.strike-dt);
            int target=(int)unitRows[k+12];
            if(target>=0){
                Enemy e=enemies.get(target);
                f.dir=e.x<f.x?'l':'r';
                if(unitRows[k+13]>0){
                    f.strike=.32f;f.tx=e.x;f.ty=e.y;sound(f.id);hits.add(new Hit(f,e,unitRows[k+13]));
                }
            }
        }
        for(int i=shots.size()-1;i>=0;i--){
            Shot shot=shots.get(i);
            shot.age+=dt;
            if(shot.age<shot.flight)continue;
            for(Fighter f:fighters){
                if(f.dead)continue;
                double distance=Math.hypot(f.x-shot.x,f.y-shot.y);
                if(shot.mortar ? distance<.067 : f==shot.target){
                    f.hp-=shot.damage;
                    if(f.hp<=0){f.dead=true;sound("death");}
                }
            }
            shots.remove(i);
        }
        boolean lost=hits.isEmpty()&&fighters.stream().allMatch(f->f.dead)&&model.units.values().stream().noneMatch(v->v>0);
        if(lost||!buildingsLeft){
            victoryDelay+=dt;
            if(victoryDelay>.8f)endBattle();
        }
    }

    private static final class Hit {
        final float x,y,damage,flight;
        final double[] style;
        final Enemy target;
        float age;
        Hit(Fighter f,Enemy enemy,float power){
            style=f.style;x=f.x;y=f.y;damage=power;target=enemy;
            flight=(float)style[1];
        }
    }
    private final ArrayList<Hit> hits=new ArrayList<>();
    private void advanceHits(float dt){
        for(int i=hits.size()-1;i>=0;i--){
            Hit hit=hits.get(i);
            float before=hit.age;
            hit.age+=dt;
            // Melee was resolved by the native step. Ranged damage lands once.
            if(!model.online&&before<hit.flight&&hit.age>=hit.flight){
                Enemy target=hit.target;
                if(!target.dead)target.hp=Math.max(0,target.hp-hit.damage);
                if(hit.style[2]>0){
                    sound("impact");
                    for(Enemy e:enemies)if(e!=target&&!e.dead&&Math.hypot(e.x-target.x,e.y-target.y)<hit.style[2])
                        e.hp=Math.max(0,e.hp-hit.damage*(float)hit.style[3]);
                }
            }
            if(hit.age>hit.flight+.46f)hits.remove(i);
        }
    }
    private final Paint sparks=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private void drawHits(Canvas c,int w,int h){
        for(Hit hit:hits){
            int row=(int)hit.style[0];
            float x=hit.target.x*w,y=hit.target.y*h-18;
            int color=row==0?0xffd69aff:row==2?0xff76efff:0xffffcf73;
            sparks.setColor(color);
            if(hit.age<hit.flight){
                float t=hit.age/hit.flight,dx=x-hit.x*w,dy=y-hit.y*h+19;
                float arc=row==4?125:row==2?12:85;
                float cx=x-dx*(1-t),cy=y-dy*(1-t)-arc*t*(1-t);
                c.save();c.translate(cx,cy);
                c.rotate((float)Math.toDegrees(Math.atan2(dy-arc*(1-2*t),dx)));
                for(int j=1;j<=6;j++){
                    sparks.setAlpha(165-24*j);
                    c.drawCircle(-j*5,0,(7-j)*(row==4?.45f:1.35f),sparks);
                }
                sparks.setAlpha(255);
                if(row==4){
                    sparks.setStrokeWidth(3);c.drawLine(-18,0,6,0,sparks);
                    c.drawLine(1,-4,8,0,sparks);c.drawLine(1,4,8,0,sparks);
                }else {c.scale(-1,1);c.drawBitmap(packs.spell(row,(int)(4*t)),null,new RectF(-34,-30,26,30),sparks);}
                c.restore();
            }else{
                float t=(hit.age-hit.flight)/.46f;
                sparks.setAlpha((int)(255*(1-t)));
                if(row<=3){
                    float r=28+38*t;
                    c.drawBitmap(packs.spell(3,(int)(4*t)),null,new RectF(x-r,y-r,x+r,y+r),sparks);
                }
                for(int j=0;j<8;j++){
                    double a=j*Math.PI/4+hit.x;
                    c.drawCircle(x+(float)Math.cos(a)*38*t,y+(float)Math.sin(a)*31*t,3*(1-t),sparks);
                }
                text(c,"−"+Math.round(hit.damage),x,y-20-t*38,16,color,Paint.Align.CENTER);
            }
        }
    }
    private static final class Shot {
        final Enemy from;
        final Fighter target;
        final float damage,flight,x,y;
        final boolean mortar;
        float age;
        Shot(Enemy source,Fighter victim,float power){
            from=source;
            target=victim;
            x=victim.x;
            y=victim.y;
            damage=power;
            mortar="mortar".equals(source.id);
            flight=mortar?.58f:.21f;
        }
    }
    private final ArrayList<Shot> shots=new ArrayList<>();
    private void drawShots(Canvas c,int w,int h){
        p.setStrokeWidth(4);
        for(Shot shot:shots){
            float t=shot.age/shot.flight;
            float dx=((shot.mortar?shot.x:shot.target.x)-shot.from.x)*w;
            float dy=((shot.mortar?shot.y:shot.target.y)-shot.from.y)*h;
            float x=shot.from.x*w+dx*t;
            float y=shot.from.y*h+dy*t-16-(shot.mortar?360:65)*t*(1-t);
            p.setColor(0xdfff8235);
            c.drawLine(x-dx*.09f,y-dy*.09f,x,y,p);
            c.drawCircle(x,y,shot.mortar?10:6,p);
            p.setColor(0xfffff5af);
            c.drawCircle(x,y,4,p);
        }
        p.setStrokeWidth(1);
    }
    private void drawField(Canvas c,int w,int h){
        p.setColor(Color.WHITE);
        p.setFilterBitmap(true);
        c.drawBitmap(packs.landscape(),null,new RectF(0,0,w,h),p);
    }
    private void effect(Canvas c,int row,int frame,float x,float y,float size){
        p.setColor(Color.WHITE);
        c.drawBitmap(packs.effect(row,frame),null,new RectF(x-size/2,y-size*.66f,x+size/2,y+size*.34f),p);
    }
    private void drawEnemies(Canvas c,int w,int h){
        float width=demon?Math.min(w*.058f,h*.115f):model.online?w*.043f:Math.min(w*.075f,h*.14f);
        for(Enemy e:enemies){
            float x=e.x*w,y=e.y*h;
            if(e.dead){
                effect(c,0,Math.abs(e.id.hashCode()%4),x,y,width);
                if(e.age<.64f)effect(c,1,(int)(e.age/.16f),x,y-width*e.age*.4f,width*1.35f);
                continue;
            }
            Bitmap b=demon?packs.fortress(e.id):packs.building(e.id);
            p.setColor(Color.WHITE);
            if(skin!=0)p.setColorFilter(tint[skin]);
            if(b!=null)drawBitmapBottom(c,b,x,y+width*.24f,width);
            p.setColorFilter(null);
            if(e.id.equals("hall"))for(int i=0;i<3;i++)if((guards&(1<<i))!=0){
                double angle=android.os.SystemClock.uptimeMillis()*.0009+i*2.094;
                drawBitmapBottom(c,packs.champion(i,Math.sin(angle)>0),x+(float)Math.cos(angle)*width,y+(float)Math.sin(angle)*width*.5f,width*.8f);
            }
            if(e.hp<e.maxHp)health(c,x,y-width*.82f,e.hp/e.maxHp);
        }
    }
    private void health(Canvas c,float x,float y,float ratio){
        p.setColor(0xcc14212c);
        c.drawRoundRect(x-23,y-4,x+23,y+4,3,3,p);
        p.setColor(ratio>.5f?0xff67e085:0xffff754d);
        c.drawRoundRect(x-21,y-2,x-21+42*ratio,y+2,2,2,p);
    }
    private void drawFighters(Canvas c,int w,int h){
        for(Fighter f:fighters){
            float x=f.x*w,y=f.y*h;
            if(f.dead){
                if(f.age<.72f)effect(c,3,(int)(f.age/.18f),x,y-80*f.age,h*.14f);
                continue;
            }
            boolean hero="guardian".equals(f.id)||"mist".equals(f.id);
            float lift=hero?12+5*(float)Math.sin(System.nanoTime()/210000000.0):0;
            if(f.pulse>0){
                float extent=(1-f.pulse/.55f)*("healer".equals(f.id)?.16f:.21f);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(4);
                p.setColor("guardian".equals(f.id)?0xffffdc58:"mist".equals(f.id)?0xffc0acff:0xff68ffca);
                p.setAlpha((int)(400*f.pulse));
                c.drawOval(x-extent*w,y-extent*h,x+extent*w,y+extent*h,p);
                p.setStyle(Paint.Style.FILL);
                p.setStrokeWidth(1);
            }
            int royal=Arrays.asList(GameModel.royals).indexOf(f.id);
            Bitmap b=royal<0?packs.unitFrame(f.id,f.dir):packs.champion(royal,f.dir=='l');
            p.setColor(0x55000000);
            c.drawOval(x-17,y+5,x+17,y+15,p);
            p.setColor(Color.WHITE);
            float width=Math.min(w*.059f,h*.12f)*(hero?1.35f:1f);
            if(f.strike>0){
                float phase=1-f.strike/.32f;
                float thrust=(float)Math.sin(phase*Math.PI);
                float tx=f.tx*w,ty=f.ty*h;
                if(f.style[1]==0)effect(c,2,(int)(phase*4),tx,ty,width*1.35f);
                x+=(tx-x)*thrust*.18f;y+=(ty-y)*thrust*.18f;
                c.save();c.rotate((f.dir=='l'?-1:1)*thrust*19,x,y);
            }
            if(b!=null)c.drawBitmap(b,null,new RectF(x-width/2,y+12-width-lift,x+width/2,y+12-lift),p);
            if(f.strike>0)c.restore();
            health(c,x,y+5-width-lift,f.hp/f.maxHp);
        }
    }
    private void drawTop(Canvas c,int w,int h){p.setColor(0xe91a2831);c.drawRoundRect(new RectF(18,14,w-18,82),19,19,p);text(c,playerName,42,46,17,Color.WHITE,Paint.Align.LEFT);text(c,"نبرد",42,68,11,0xffa8bbc2,Paint.Align.LEFT);int sec=Math.max(0,(int)((DURATION_MS-(System.currentTimeMillis()-started)+999)/1000));text(c,String.format(Locale.US,"%d:%02d",sec/60,sec%60),w/2f,55,24,Color.WHITE,Paint.Align.CENTER);int destruction=destruction(),stars=NativeBridge.battleStars(destruction,townHallDown);text(c,destruction+"٪",w-210,47,18,Color.WHITE,Paint.Align.LEFT);drawStars(c,w-120,25,stars,26,31);p.setColor(0xff10151e);c.drawRoundRect(w-300,60,w-125,68,4,4,p);
        p.setColor(0xffffad38);c.drawRoundRect(w-300,60,w-300+destruction*1.75f,68,4,4,p);}
    private void drawStars(Canvas c,float x,float y,int count,float size,float step){for(int i=0;i<3;i++){Bitmap star=packs.ui("star");RectF r=new RectF(x+i*step,y,x+i*step+size,y+size);if(star!=null){p.setAlpha(i<count?255:55);c.drawBitmap(star,null,r,p);p.setAlpha(255);}else text(c,i<count?"★":"☆",r.centerX(),r.bottom,20,i<count?0xffffcf45:0xff71818a,Paint.Align.CENTER);}}
    private void drawTroopBar(Canvas c,int w,int h){cards.clear();p.setColor(0xf2162229);c.drawRect(0,h*.82f,w,h,p);int available=0;for(GameCatalog.UnitSpec u:GameCatalog.UNITS)if(model.units.getOrDefault(u.id,0)>0)available++;if(available==0){text(c,"نیرویی برای اعزام باقی نمانده",w/2f,h*.91f,17,0xffd7e0e4,Paint.Align.CENTER);return;}float gap=5,cardW=Math.min(122f,(w-40-gap*(available-1))/available),total=available*cardW+(available-1)*gap,x=(w-total)/2f,y=h*.835f,cardH=h*.145f;for(GameCatalog.UnitSpec u:GameCatalog.UNITS){int count=model.units.getOrDefault(u.id,0);if(count<=0)continue;RectF r=new RectF(x,y,x+cardW,y+cardH);cards.add(new Card(u.id,r));boolean sel=u.id.equals(selected);p.setColor(sel?0xfff0b934:0xff384a54);c.drawRoundRect(r,14,14,p);Bitmap b=packs.unit(u.id);if(b!=null)c.drawBitmap(b,null,new RectF(r.centerX()-cardW*.29f,r.top+3,r.centerX()+cardW*.29f,r.bottom-23),p);text(c,"×"+count,r.right-4,r.top+18,14,Color.WHITE,Paint.Align.RIGHT);text(c,u.name,r.centerX(),r.bottom-7,12,Color.WHITE,Paint.Align.CENTER);x+=cardW+gap;}}
    private int destruction(){int dead=0;for(Enemy e:enemies)if(e.dead)dead++;return Math.round(dead*100f/enemies.size());}
    private void endBattle(){if(ended)return;ended=true;finalDestruction=destruction();finalStars=NativeBridge.battleStars(finalDestruction,townHallDown);int[]reward=NativeBridge.battleReward(model.level,finalDestruction,finalStars);finalGold=reward!=null&&reward.length>0?Math.max(0,reward[0]):0;finalElixir=reward!=null&&reward.length>1?Math.max(0,reward[1]):0;rewardApplied=true;invalidate();}
    private void drawResult(Canvas c,int w,int h){p.setColor(0xcc071014);c.drawRect(0,0,w,h,p);RectF panel=new RectF(w*.23f,h*.18f,w*.77f,h*.76f);p.setColor(0xff253740);c.drawRoundRect(panel,30,30,p);p.setColor(Color.WHITE);c.drawBitmap(packs.panel(2),null,panel,p);text(c,finalStars>=1?"پیروزی":"نبرد تمام شد",w/2f,h*.29f,30,Color.WHITE,Paint.Align.CENTER);drawStars(c,w/2f-55,h*.34f,finalStars,34,38);text(c,finalDestruction+"٪ تخریب",w/2f,h*.49f,20,Color.WHITE,Paint.Align.CENTER);text(c,model.online?"ثبت نتیجه با بازگشت به دهکده":"ذخیره در دهکده با بازگشت",w/2f,h*.57f,14,0xffe6f0e4,Paint.Align.CENTER);returnButton.set(w*.38f,h*.63f,w*.62f,h*.71f);p.setColor(0xffd9952c);c.drawRoundRect(returnButton,16,16,p);text(c,"بازگشت",returnButton.centerX(),returnButton.centerY()+6,15,Color.WHITE,Paint.Align.CENTER);}
    @Override public boolean onTouchEvent(MotionEvent e){if(e.getAction()!=MotionEvent.ACTION_DOWN)return true;float x=e.getX()/densityScale(),y=e.getY()/densityScale();if(victoryDelay>0&&!ended)return true;if(ended){if(returnButton.contains(x,y)&&rewardApplied){rewardApplied=false;listener.finishBattle(finalGold,finalElixir,finalStars,finalDestruction);}return true;}if(skillTap(x,y))return true;if(model.online){
            if(busy||response!=null)return true;
            if(send.contains(x,y)){
                if(fighters.isEmpty()){((MainActivity)getContext()).cancelRaid();return true;}
                busy=true;
                JSONArray commands=new JSONArray();
                for(Fighter f:fighters){
                    Map<String,Object> cmd=new HashMap<>();
                    cmd.put("ability",f.ability);cmd.put("id",f.id);cmd.put("x",f.x);cmd.put("y",f.y);commands.put(new JSONObject(cmd));
                }
                ((MainActivity)getContext()).resolveRaid(this,commands);return true;
            }
            if(fighters.size()>=48)return true;
        }
        for(Card card:cards)if(card.rect.contains(x,y)){selected=selected!=null&&selected.equals(card.id)?null:card.id;invalidate();return true;}if(y<logicalHeight()*.12f||y>logicalHeight()*.82f||selected==null)return true;int count=model.units.getOrDefault(selected,0);if(count<=0){selected=null;return true;}float nx=Math.max(.07f,Math.min(.93f,x/logicalWidth())),ny=Math.max(.14f,Math.min(.78f,y/logicalHeight()));fighters.add(new Fighter(selected,nx,ny));model.units.put(selected,count-1);if(count-1<=0)selected=null;invalidate();return true;}
    private void drawBitmapBottom(Canvas c,Bitmap b,float cx,float bottom,float max){float scale=Math.min(max/Math.max(1,b.getWidth()),max/Math.max(1,b.getHeight()));float ww=b.getWidth()*scale,hh=b.getHeight()*scale;c.drawBitmap(b,null,new RectF(cx-ww/2,bottom-hh,cx+ww/2,bottom),p);}
    private void text(Canvas c,String s,float x,float y,float size,int color,Paint.Align align){p.setShader(null);p.setTypeface(dry);p.setColor(color);p.setTextSize(size);p.setTextAlign(align);c.drawText(s,x,y,p);}
    private static final class Enemy{final String id;final float x,y,maxHp;final int level;final float[] defense;float hp,cooldown,age;boolean dead;Enemy(String id,float x,float y,int level,float hp){this.id=id;this.x=x;this.y=y;this.level=level;this.hp=hp;this.maxHp=hp;defense=NativeBridge.buildingCombat(id,level);}}
    private static final class Fighter{final double[] style;final String id;float x,y,cooldown,hp=150,maxHp,skillTimer,pulse,age,strike,tx,ty;char dir='f';boolean dead,ability;Fighter(String id,float x,float y){style=NativeBridge.strike(id);this.id=id;this.x=x;this.y=y;GameCatalog.UnitSpec u=GameCatalog.unit(id);if(u!=null)hp=110+u.power*6;maxHp=hp;}}
    private static final class Card{final String id;final RectF rect;Card(String id,RectF rect){this.id=id;this.rect=new RectF(rect);}}

    private float densityScale(){return Math.max(.01f,Math.min(getWidth()/1080f,getHeight()/610f));}
    private int logicalWidth(){return Math.round(getWidth()/densityScale());}
    private int logicalHeight(){return Math.round(getHeight()/densityScale());}
}
