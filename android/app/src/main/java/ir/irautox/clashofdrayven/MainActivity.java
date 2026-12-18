package ir.irautox.clashofdrayven;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.text.InputType;
import android.view.*;
import android.view.animation.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity implements GameView.Listener {
    private final ExecutorService io=Executors.newSingleThreadExecutor();private final Handler main=new Handler(Looper.getMainLooper());
    Soundscape sounds;
    private ApiClient api;private GameModel model;private GameView game;private PackManager packs;private OfflineStore offline;private boolean savePending;private String playerName="فرمانده",activeMatchId=null;private JSONObject activeMatch=null;private Typeface vazir=Typeface.DEFAULT,magic=Typeface.DEFAULT_BOLD;private Dialog currentPanel;private TextView loadingStatus,loadingTip;private ProgressBar loadingBar;private int dots=0;
    private final Runnable dotsRun=new Runnable(){public void run(){if(loadingStatus!=null){dots=(dots+1)%4;StringBuilder s=new StringBuilder("در حال بارگذاری");for(int i=0;i<dots;i++)s.append('.');loadingStatus.setText(s.toString());main.postDelayed(this,420);}}};
    private final Runnable offlineProduction=new Runnable(){public void run(){if(model!=null&&!model.online){model.applyProduction();offline.save(model);if(game!=null)game.invalidate();}main.postDelayed(this,1800);}};
    private final Runnable onlineRefresh=new Runnable(){public void run(){if(model!=null&&model.online&&api!=null){io.execute(()->{try{GameModel fresh=api.state();main.post(()->{model=fresh;playerName=fresh.username;game.refreshModel(fresh);});}catch(Exception ignored){}});}if(model!=null&&model.online)main.postDelayed(this,model.jobs.isEmpty()?15000:3000);}};

    @Override protected void onCreate(Bundle b){super.onCreate(b);sounds=new Soundscape(this);sounds.intro();getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);getWindow().getDecorView().setSystemUiVisibility(5894);SharedPreferences prefs=getPreferences(0);

        offline=new OfflineStore(this);try{vazir=Typeface.createFromAsset(getAssets(),"fonts/vazir.ttf");}catch(Exception ignored){}try{magic=Typeface.createFromAsset(getAssets(),"fonts/irautox_magic_5.ttf");}catch(Exception ignored){}showBrandSplash();main.postDelayed(this::showLoading,1750);}
    @Override protected void onPause(){sounds.resume(false);super.onPause();}
    @Override protected void onResume(){super.onResume();sounds.resume(true);if(returning){returning=false;checkPayment();}}
    @Override protected void onDestroy(){sounds.close();main.removeCallbacksAndMessages(null);io.shutdownNow();if(currentPanel!=null)currentPanel.dismiss();super.onDestroy();}

    private void showBrandSplash(){
        FrameLayout screen=new FrameLayout(this);
        screen.setBackgroundColor(0xff071c27);
        ImageView mark=new ImageView(this);
        mark.setImageResource(R.drawable.griffin);
        int size=(int)(getResources().getDisplayMetrics().heightPixels*.36f);
        FrameLayout.LayoutParams badge=new FrameLayout.LayoutParams(size,size,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        badge.topMargin=size/3;
        screen.addView(mark,badge);
        TextView brand=new TextView(this);
        brand.setText("iRauTox");brand.setTextColor(0xffffd681);
        brand.setGravity(Gravity.CENTER);brand.setLetterSpacing(.15f);
        brand.setTypeface(Typeface.DEFAULT_BOLD);
        brand.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,size*.17f);
        FrameLayout.LayoutParams line=new FrameLayout.LayoutParams(-1,size/3,Gravity.TOP);
        line.topMargin=size*4/3;screen.addView(brand,line);
        brand.setAlpha(0f);brand.animate().alpha(1).setStartDelay(200).setDuration(440).start();
        ImageView logo=new ImageView(this);
        logo.setImageBitmap(PackManager.bundled(this,"title"));
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        screen.addView(logo,new FrameLayout.LayoutParams((int)(getResources().getDisplayMetrics().widthPixels*.52f),size,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL));
        logo.setTranslationY(-size*.08f);logo.setAlpha(0f);
        logo.animate().alpha(1f).setDuration(530).start();
        setContentView(screen);
    }
    private void showLoading(){
        sounds.scene(false);
        FrameLayout root=authBackground();
        int w=getResources().getDisplayMetrics().widthPixels,h=getResources().getDisplayMetrics().heightPixels;
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        ImageView brand=new ImageView(this);
        brand.setImageBitmap(PackManager.bundled(this,"title"));
        box.addView(brand,lp(-1,(int)(h*.35f),0,dp(8)));
        loadingStatus=label("آماده‌سازی",15,0xffffe6ae,Gravity.CENTER);
        box.addView(loadingStatus,lp(-1,-2,0,0));
        FrameLayout track=new FrameLayout(this);
        Bitmap atlas=PackManager.bundled(this,"hud");
        ImageView frame=new ImageView(this);
        frame.setImageBitmap(Bitmap.createBitmap(atlas,0,atlas.getHeight()*3/4,atlas.getWidth(),atlas.getHeight()/4));
        frame.setScaleType(ImageView.ScaleType.FIT_XY);
        track.addView(frame,new FrameLayout.LayoutParams(-1,-1));
        loadingBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        loadingBar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffffb636));
        loadingBar.setMax(100);
        int width=Math.min(dp(470),(int)(w*.61f));
        track.addView(loadingBar,new FrameLayout.LayoutParams((int)(width*.62f),dp(11),Gravity.CENTER));
        box.addView(track,lp(width,dp(50),0,0));
        loadingTip=label(NativeBridge.loadingTip(modelSeed()),12,0xffc7e9ef,Gravity.CENTER);
        box.addView(loadingTip,lp(-1,-2,0,dp(16)));
        root.addView(box,new FrameLayout.LayoutParams((int)(w*.62f),-1,Gravity.RIGHT));
        setContentView(root);
        bootstrap();
    }
    private void progress(int value,String stage){
        main.post(()->{if(loadingBar!=null){loadingBar.setProgress(value,true);loadingStatus.setText(stage+"   "+value+"٪");}});
    }
    private int modelSeed(){return(int)(System.currentTimeMillis()/1000L);}
    private void bootstrap(){io.execute(()->{try{progress(6,"آماده‌سازی دشت پارس");packs=PackManager.prepare(this,(p,s)->progress(Math.min(90,p),s));progress(92,"بررسی اتصال به سرور");api=new ApiClient(this);boolean server=false;try{server=api.health().optBoolean("ok",false);}catch(Exception ignored){}progress(97,server?"سرور بازی پاسخ داد":"حالت آفلاین آماده است");Thread.sleep(350);progress(100,"قلمرو آماده است");final boolean online=server;main.postDelayed(()->afterLoad(online),450);}catch(Exception ex){main.post(()->fatal(ex));}});}
    private void afterLoad(boolean serverReachable){main.removeCallbacks(dotsRun);if(model!=null&&!model.online&&game!=null&&model==refreshVillage){refreshVillage=null;launch(model);return;}if(serverReachable&&api.hasSession()){io.execute(()->{try{JSONObject profile=api.profile();GameModel m=api.state();m.online=true;String n=userFrom(profile,m.username);m.username=n;main.post(()->{launch(m);if(getPreferences(0).contains(pendingKey()))checkPayment();});}catch(Exception ex){api.clear();main.post(this::showEntry);}});}else if(!api.hasSession()&&!getPreferences(0).getBoolean("prologueWon",false)){
            GameModel guest=offline.load();
            if(guest==null)guest=GameModel.freshOffline();
            guest.username="فرمانده مهمان";launch(guest);
            if(guest.tutorialDone)invasion();
        }else if(!api.hasSession()&&offline.load()!=null)launch(offline.load());else showEntry();}

    private void showEntry(){FrameLayout root=authBackground();LinearLayout card=card();card.setGravity(Gravity.CENTER_HORIZONTAL);ImageView emblem=new ImageView(this);emblem.setImageBitmap(packs.image("title"));card.addView(emblem,lp(-1,dp(86),0,dp(4)));card.addView(label("ورود، ساخت حساب یا ادامه به‌عنوان مهمان",12,0xffa9c5cc,Gravity.CENTER),lp(-1,-2,0,dp(9)));Button login=gameButton("ورود به حساب",0xffd18431),register=gameButton("شروع فرمانده جدید",0xff3a985e),guest=gameButton("ادامه به‌عنوان مهمان",0xff3a505b);card.addView(login,lp(-1,dp(54),0,dp(10)));card.addView(register,lp(-1,dp(54),0,dp(10)));card.addView(guest,lp(-1,dp(50),0,0));login.setOnClickListener(v->showAuth(false));register.setOnClickListener(v->showAuth(true));guest.setOnClickListener(v->{GameModel m=offline.load();if(m==null)m=GameModel.freshOffline();m.online=false;launch(m);});FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(Math.min(dp(470),(int)(getResources().getDisplayMetrics().widthPixels*.48f)),-2,Gravity.RIGHT|Gravity.CENTER_VERTICAL);cp.rightMargin=dp(55);entryCard(root,card,cp);}
    private String proposedName="";
    private void showAuth(boolean register){FrameLayout root=authBackground();LinearLayout card=card();card.addView(titleLabel(register?"ساخت حساب":"خوش برگشتی",26,0xffffd26d,Gravity.CENTER),lp(-1,-2,0,dp(18)));EditText user=field(register?"نام فرمانده":"نام فرمانده یا ایمیل",false),email=field("ایمیل",false),pass=field("رمز عبور",true),otp=field("کد ۶ رقمی (اگر فعال است)",false);if(register)user.setText(proposedName);otp.setInputType(InputType.TYPE_CLASS_NUMBER);if(register){card.addView(user,lp(-1,dp(50),0,dp(8)));card.addView(email,lp(-1,dp(50),0,dp(8)));card.addView(pass,lp(-1,dp(50),0,dp(12)));}else{card.addView(user,lp(-1,dp(50),0,dp(8)));card.addView(pass,lp(-1,dp(50),0,dp(8)));card.addView(otp,lp(-1,dp(50),0,dp(12)));}TextView status=label("ارتباط رمزگذاری‌شده",11,0xffa7bec5,Gravity.CENTER);Button go=gameButton(register?"ساخت حساب و شروع":"ورود",0xffd18431),back=gameButton("بازگشت",0xff344b55);card.addView(status,lp(-1,-2,0,dp(10)));card.addView(go,lp(-1,dp(52),0,dp(8)));card.addView(back,lp(-1,dp(46),0,0));back.setOnClickListener(v->showEntry());go.setOnClickListener(v->{String u=user.getText().toString().trim(),pw=pass.getText().toString();if(u.isEmpty()||pw.length()<8||(register&&email.getText().toString().trim().isEmpty())){status.setText("اطلاعات لازم را کامل کن");return;}go.setEnabled(false);status.setText("در حال اتصال به سرور...");io.execute(()->{try{JSONObject auth=register?api.register(u,email.getText().toString().trim(),pw):api.login(u,pw,otp.getText().toString());GameModel m=api.state();m.online=true;m.username=userFrom(auth,u);GameModel finalM=m;main.post(()->launch(finalM));}catch(Exception ex){main.post(()->{status.setText(ex.getMessage());go.setEnabled(true);});}});});FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(Math.min(dp(500),(int)(getResources().getDisplayMetrics().widthPixels*.50f)),-2,Gravity.RIGHT|Gravity.CENTER_VERTICAL);cp.rightMargin=dp(50);entryCard(root,card,cp);}
    private FrameLayout authBackground(){FrameLayout root=new FrameLayout(this);root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);ImageView bg=new ImageView(this);bg.setImageBitmap(packs==null?PackManager.bundled(this,"loading"):packs.image("loading"));bg.setScaleType(ImageView.ScaleType.CENTER_CROP);root.addView(bg,new FrameLayout.LayoutParams(-1,-1));View shade=new View(this);shade.setBackgroundColor(0x44000000);root.addView(shade,new FrameLayout.LayoutParams(-1,-1));return root;}
    private String userFrom(JSONObject root,String fallback){JSONObject u=root==null?null:root.optJSONObject("user");String n=u==null?null:u.optString("username",null);return n==null||n.trim().isEmpty()?fallback:n.trim();}

    private void launch(GameModel m){sounds.scene(false);model=m;playerName=m.username==null?playerName:m.username;game=new GameView(this,model,packs,playerName,this);setContentView(game);main.removeCallbacks(offlineProduction);main.removeCallbacks(onlineRefresh);if(model.online)main.postDelayed(onlineRefresh,15000);else main.postDelayed(offlineProduction,1800);if(!model.tutorialDone)main.postDelayed(()->{if(model==m){if(m.online){completeTutorial();showTutorial(4);}else showTutorial(0);}},500);
        else if(m.online&&!m.raidNotice.isEmpty())game.showToast("حمله به قلعه • "+m.raidNotice+" • حمله بعدی انتقام است");}
    private void showTutorial(int step){
        String[] speech={"فرمانده، به پارس خوش آمدی. کاخ و سربازخانه‌ات آماده‌اند. برای دیدن دشت، نقشه را بکش.",
            "ابتدا پیشتاز و تیرانداز آموزش بده. با ارتقای سربازخانه نیروهای تازه آزاد می‌شوند.",
            "با ساخت تالار قهرمانان، شاهان به گشت و دفاع از سرزمینت می‌پیوندند.",
            "از گردنه صدای طبل می‌آید… دیوها از سمت غرب نزدیک می‌شوند!",
            "پیروز شدی! از بازار، معدن بساز. روی سازنده بزن تا زمان باقی‌مانده را ببینی یا با الماس کار را تمام کنی.",
            "در سربازخانه با + و − تعداد را انتخاب کن. با ارتقای کاخ و سربازخانه، ساختمان و نیروی تازه آزاد می‌شود.",
            "از نبرد وارد تالار جنگ شو. دژ اول را فتح کن و در تالار شاهان قهرمانت را ارتقا بده."};
        if(step>=speech.length)return;
        Dialog d=new Dialog(this,android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        FrameLayout root=new FrameLayout(this);
        ImageView guide=new ImageView(this);guide.setImageBitmap(packs.image("guide"));
        guide.setScaleType(ImageView.ScaleType.FIT_END);
        int width=getResources().getDisplayMetrics().widthPixels;
        root.addView(guide,new FrameLayout.LayoutParams((int)(width*.28),-1,Gravity.RIGHT|Gravity.BOTTOM));
        LinearLayout bubble=new LinearLayout(this);bubble.setOrientation(LinearLayout.VERTICAL);
        bubble.setPadding(dp(14),dp(8),dp(14),dp(8));bubble.setBackground(round(0xfffce6b6,dp(22),0xffbd7b39));
        bubble.addView(label("آرتمیس",17,0xff963a1b,Gravity.RIGHT));
        bubble.addView(label(speech[step],13,0xff392819,Gravity.RIGHT));
        Button next=gameButton(step==3?"آماده‌باش":step==6?"شروع فرماندهی":"ادامه",0xff18766b);
        bubble.addView(next,lp(-1,dp(46),dp(10),0));
        ScrollView scroll=new ScrollView(this);scroll.addView(bubble);
        FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams((int)(width*.45),-2,Gravity.CENTER_VERTICAL|Gravity.LEFT);
        pos.leftMargin=(int)(width*.25);root.addView(scroll,pos);
        next.setOnClickListener(v->{d.dismiss();if(step==3)completeTutorial();else if(step<6)showTutorial(step+1);});
        d.setContentView(root);d.setCancelable(false);d.show();
    }
    private void chooseName(){
        launch(model);
        Dialog dialog=panelDialog("پیروزی • نام خود را وارد کن");
        EditText name=field("نام فرمانده",false);
        panelBody(dialog).addView(name,lp(-1,dp(50),dp(12),dp(8)));
        Button save=gameButton("ادامه در سرزمین من",0xff267567);
        panelBody(dialog).addView(save,lp(-1,dp(50),0,0));
        save.setOnClickListener(v->{
            String n=name.getText().toString().trim();
            if(n.length()<3||n.length()>20){toast("نام باید ۳ تا ۲۰ حرف باشد");return;}
            model.username=n;offline.save(model);
            getPreferences(0).edit().putBoolean("prologueWon",true).apply();
            proposedName=n;dialog.dismiss();
            main.removeCallbacks(offlineProduction);
            new AlertDialog.Builder(this).setTitle("ذخیرهٔ فرمانده "+n)
                .setMessage("برای بازی آنلاین حساب بساز. پیشرفت مهمان روی همین دستگاه می‌ماند.")
                .setPositiveButton("ساخت حساب",(box,i)->showAuth(true))
                .setNeutralButton("ورود",(box,i)->showAuth(false))
                .setNegativeButton("مهمان",(box,i)->{launch(model);showTutorial(4);})
                .setCancelable(false).show();
        });
        dialog.setCancelable(false);dialog.show();
    }
    private void invasion(){
        game.invade(()->revenge());
    }
    private void revenge(){
        Dialog d=panelDialog("دیوها به کاخ آسیب زدند");
        LinearLayout body=panelBody(d);
        body.addView(label("شاهین زرین را از نوار پایین انتخاب کن و نزدیک کاخ دشمن فرود بیاور.",15,Color.WHITE,Gravity.CENTER));
        Button fight=gameButton("انتقام از سپاه دیوها",0xffad4828);
        body.addView(fight,lp(-1,dp(54),dp(10),0));
        fight.setOnClickListener(v->{
            d.dismiss();
            try{
                JSONArray base=new JSONArray();
                String[] ids={"townhall","goldmine","cannon"};
                for(int i=0;i<3;i++)base.put(new JSONObject().put("definitionId",ids[i]).put("x",5+i*4).put("y",9));
                JSONObject enemyBase=new JSONObject().put("state",new JSONObject().put("buildings",base));
                GameModel rehearsal=new GameModel();rehearsal.units.put("guardian",3);
                main.removeCallbacks(offlineProduction);sounds.scene(true);
                setContentView(new BattleView(this,rehearsal,packs,playerName,new JSONObject().put("skin",2).put("defender",enemyBase),
                    (gold,elixir,stars,damage)->{
                        sounds.scene(false);
                        if(stars==0){launch(model);invasion();return;}
                        chooseName();
                    }));
            }catch(JSONException e){launch(model);}
        });
        d.setCancelable(false);d.show();
    }
    private void completeTutorial(){if(model.tutorialDone)return;model.tutorialDone=true;if(model.online){io.execute(()->{try{JSONObject r=api.tutorialComplete();GameModel m=GameModel.from(r);m.online=true;main.post(()->{model=m;launch(model);});}catch(Exception ex){main.post(()->game.showToast("آموزش تمام شد؛ هدیه پس از اتصال دریافت می‌شود"));}});}else{if(!model.starterGiftClaimed){model.gold+=3000;model.elixir+=3000;model.gems+=25;model.starterGiftClaimed=true;}offline.save(model);game.showToast("هدیه شروع: ۳۰۰۰ طلا • ۳۰۰۰ اکسیر • ۲۵ جم");game.invalidate();
        if(!getPreferences(0).getBoolean("prologueWon",false))invasion();}}

    @Override public void moveBuilding(GameModel.Building b,int x,int y){
        if(model.at(x,y)!=null)return;
        if(!model.online){
            b.x=x;
            b.y=y;
            offline.save(model);
            game.invalidate();
            return;
        }
        io.execute(()->{
            try{
                JSONObject data=new JSONObject().put("instanceId",b.instance).put("x",x).put("y",y);
                GameModel fresh=GameModel.from(api.request("POST","/api/v1/buildings/move",data,true));
                fresh.online=true;
                main.post(()->{model=fresh;game.refreshModel(fresh);});
            }catch(Exception e){main.post(()->toast("جابجایی انجام نشد"));}
        });
    }
    private boolean placing;
    @Override public void placeBuilding(GameCatalog.BuildingSpec s,int x,int y){if(model.at(x,y)!=null||placing)return;model.settle();
        if(model.jobs.size()>=model.builders&&NativeBridge.rule(22,s.id,1)>0){builders();return;}
        if(model.count(s.id)>=NativeBridge.limit(s.id,model.levelOf("townhall"))){toast("برای این ساختمان کاخ را ارتقا بده");return;}if(model.online){int oldG=model.gold,oldE=model.elixir,oldM=model.gems;if(!model.spend(s.currency,s.cost)){game.showToast("منابع کافی نیست");return;}GameModel.Building b=new GameModel.Building(UUID.randomUUID().toString(),s.id,x,y,1);model.buildings.add(b);placing=true;savePending=true;game.invalidate();io.execute(()->{try{JSONObject r=api.syncLayout(model);GameModel fresh=GameModel.from(r);fresh.online=true;main.post(()->{placing=false;model=fresh;game.refreshModel(fresh);});}catch(Exception ex){main.post(()->{placing=false;model.buildings.remove(b);model.gold=oldG;model.elixir=oldE;model.gems=oldM;game.showToast("ساخت توسط سرور تایید نشد");game.invalidate();});}});}else{if(!model.spend(s.currency,s.cost)){game.showToast("منابع کافی نیست");return;}GameModel.Building added=new GameModel.Building(UUID.randomUUID().toString(),s.id,x,y,0);model.buildings.add(added);model.queue(added);offline.save(model);game.showToast(added.level==0?"ساخت آغاز شد":"ساخته شد");game.invalidate();}}
    @Override public void upgrade(GameModel.Building b){if(model.jobs.containsKey(b.instance)||model.jobs.size()>=model.builders){builders();return;}int cost=NativeBridge.upgradeCost(b.id,b.level);if(cost<0){game.showToast("این ساختمان در حداکثر سطح است");return;}if(model.online){io.execute(()->{try{JSONObject r=api.upgrade(b.instance);GameModel fresh=GameModel.from(r);fresh.online=true;main.post(()->{model=fresh;launch(model);game.showToast("ارتقا آغاز شد");});}catch(Exception ex){main.post(()->game.showToast(ex.getMessage()));}});}else{if(!model.spend("gold",cost)){game.showToast("طلای کافی نیست");return;}model.queue(b);offline.save(model);game.showToast("ارتقا آغاز شد");game.invalidate();}}
    private void change(Dialog d,String path,String key,int price,Runnable offlineChange){
        if(!model.online){
            offlineChange.run();offline.save(model);game.invalidate();d.dismiss();return;
        }
        d.dismiss();
        io.execute(()->{try{
            JSONObject data=new JSONObject().put("price",price).put("instanceId",key).put("hero",key);
            GameModel next=GameModel.from(api.request("POST","/api/v1/"+path,data,true));next.online=true;
            main.post(()->{model=next;game.refreshModel(next);});
        }catch(Exception e){main.post(()->toast("عملیات انجام نشد؛ موجودی و زمان را بررسی کن"));}});
    }
    @Override public void builders(){
        model.settle();
        Dialog d=panelDialog("کارگاه سازندگان");
        LinearLayout list=panelBody(d);
        list.addView(label("آزاد "+(model.builders-model.jobs.size())+" از "+model.builders+"     •     "+model.gems+" الماس",15,Color.WHITE,Gravity.CENTER));
        int cost=NativeBridge.rule(23,"",model.builders);
        if(cost>0){
            Button buy=gameButton("استخدام سازنده • "+cost+" الماس",0xff287663);
            buy.setEnabled(cost<=model.gems);
            buy.setOnClickListener(v->change(d,"builders/buy","",cost,()->{if(model.spend("gems",cost))model.builders++;}));
            list.addView(buy,lp(-1,dp(54),dp(8),dp(12)));
        }
        for(GameModel.Building b:model.buildings)if(model.jobs.containsKey(b.instance)){
            Button skip=gameButton("",0xff925326);
            String name=GameCatalog.building(b.id).name;
            list.addView(skip,lp(-1,dp(56),0,dp(6)));
            skip.post(new Runnable(){public void run(){
                if(!d.isShowing())return;
                int left=model.remaining(b),price=NativeBridge.rule(24,"",left);
                skip.setText(name+" • "+left+" ثانیه • پایان فوری "+price+" الماس");
                skip.setEnabled(price<=model.gems);
                skip.setOnClickListener(v->change(d,"builders/skip",b.instance,price,()->{if(model.spend("gems",price))model.complete(b);}));
                if(left>0)skip.postDelayed(this,1000);
                else{d.dismiss();if(model.online){main.removeCallbacks(onlineRefresh);onlineRefresh.run();}else{model.settle();offline.save(model);game.invalidate();}}
            }});
        }
        d.show();
    }
    private void room(Dialog d,LinearLayout body,String art){
        LinearLayout shell=(LinearLayout)body.getParent().getParent();
        shell.setBackgroundColor(Color.TRANSPARENT);
        ((ViewGroup)shell.getParent()).removeView(shell);
        FrameLayout room=new FrameLayout(this);
        ImageView mural=new ImageView(this);
        mural.setImageBitmap(packs.image(art));mural.setScaleType(ImageView.ScaleType.CENTER_CROP);
        room.addView(mural,new FrameLayout.LayoutParams(-1,-1));
        shell.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0x40051a22,0xdd051a22,0xf008202c}));
        int width=getResources().getDisplayMetrics().widthPixels;
        room.addView(shell,new FrameLayout.LayoutParams(Math.min(width,Math.max(dp(335),(int)(width*.56f))),-1,Gravity.RIGHT));
        d.setContentView(room);d.getWindow().setLayout(-1,-1);
    }
    @Override public void shop(){market(0);}
    private void market(int category){
        Dialog d=panelDialog("بازار پارس");LinearLayout body=panelBody(d);
        room(d,body,"market");
        LinearLayout tabs=new LinearLayout(this);
        String[] names={"فروشگاه","ساختمان","تجهیزات","ویژه"};
        for(int i=0;i<names.length;i++){
            int tab=i;
            Button item=gameButton(names[i],i==category?0xffb97827:0xff265667);
            item.setOnClickListener(v->{d.dismiss();market(tab);});
            LinearLayout.LayoutParams slot=new LinearLayout.LayoutParams(0,dp(46),1);slot.setMargins(dp(2),0,dp(2),dp(8));
            tabs.addView(item,slot);
        }
        body.addView(tabs);
        if(category==3)offers(d,body);
        if(category==0)realShop(d,body);
        if(category==2)equipment(d,body);
        TextView gems=label("جم: "+model.gems+" • برای قهرمان‌ها و کالاهای ویژه",12,0xff50e0ae,Gravity.RIGHT);body.addView(gems,lp(-1,-2,0,dp(12)));
        Button legend=gameButton("گنجینهٔ شاهان  •  "+(model.kings==0?"۲۵٪ تخفیف نخستین پک":"فرماندهان من"),0xff86511e);
        chestIcon(legend,2);
        Button supplies=gameButton("توشهٔ سپاه • ۲۵۰۰ طلا و ۲۵۰۰ اکسیر • ۲۵ الماس",0xff237474);
        chestIcon(supplies,0);
        if(category==0)body.addView(supplies,lp(-1,dp(54),0,dp(9)));
        supplies.setOnClickListener(v->{
            if(model.gems<25){toast("الماس کافی نیست");return;}
            supplies.setEnabled(false);
            if(!model.online){
                model.spend("gems",25);model.gold+=2500;model.elixir+=2500;
                offline.save(model);game.invalidate();d.dismiss();sounds.hit("reward");toast("توشه دریافت شد");
            }else io.execute(()->{try{
                GameModel next=GameModel.from(api.buy("supplies"));next.online=true;
                main.post(()->{model=next;game.refreshModel(next);d.dismiss();sounds.hit("reward");toast("توشه دریافت شد");});
            }catch(Exception e){main.post(()->{supplies.setEnabled(true);toast(e.getMessage());});}});
        });
        legend.setOnClickListener(v->{d.dismiss();legends();});
        if(category==2)body.addView(legend,lp(-1,dp(50),0,dp(12)));if(category==1)for(GameCatalog.BuildingSpec s:GameCatalog.BUILDINGS){Button b=gameButton(s.name+"    "+s.cost+" "+GameCatalog.currencyName(s.currency),0xff344d58);BitmapDrawable icon=new BitmapDrawable(getResources(),packs.building(s.id));icon.setBounds(0,0,dp(78),dp(78));b.setCompoundDrawables(icon,null,null,null);
            int built=model.count(s.id),limit=NativeBridge.limit(s.id,model.levelOf("townhall"));
            b.append("  •  "+built+"/"+limit);b.setEnabled(built<limit);if(built>=limit)b.setAlpha(.6f);
            body.addView(b,lp(-1,dp(86),0,dp(8)));b.setOnClickListener(v->{d.dismiss();game.selectBuilding(s);});}Button hero=gameButton("شاهین زرین • ۱۵۰ جم",0xff694f91);chestIcon(hero,1);if(category==2)body.addView(hero,lp(-1,dp(50),0,0));hero.setOnClickListener(v->{if(!model.online){if(model.spend("gems",150)){model.units.put("guardian",model.units.getOrDefault("guardian",0)+1);offline.save(model);game.invalidate();toast("شاهین زرین به ارتش پیوست");}else toast("جم کافی نیست");d.dismiss();return;}io.execute(()->{try{JSONObject r=api.buy("hero_guardian");GameModel fresh=GameModel.from(r);fresh.online=true;main.post(()->{d.dismiss();model=fresh;launch(model);});}catch(Exception ex){main.post(()->toast(ex.getMessage()));}});});d.show();}
    private void offers(Dialog d,LinearLayout body){
        TextView note=label(model.online?"دریافت پیشنهاد…":"برای پیشنهادهای ویژه وارد حساب شو",15,Color.WHITE,Gravity.CENTER);
        body.addView(note);if(!model.online)return;
        io.execute(()->{try{
            JSONObject r=api.request("GET","/api/v1/offers",null,true);
            int price=r.getInt("price"),left=r.getInt("left");
            main.post(()->{
                if(!d.isShowing())return;
                note.setText("گنج جشن • "+left+" خرید باقی‌مانده");
                ImageView art=new ImageView(this);
                art.setImageBitmap(packs.offerImage(r.optString("image")));body.addView(art,lp(-1,dp(120),0,0));
                Button claim=gameButton(r.optInt("gold")+" طلا و "+r.optInt("elixir")+" اکسیر • "+price+" الماس",0xff986523);
                body.addView(claim,lp(-1,dp(56),0,0));claim.setEnabled(left>0);
                claim.setOnClickListener(v->{
                    claim.setEnabled(false);
                    io.execute(()->{try{
                        GameModel next=GameModel.from(api.request("POST","/api/v1/shop/buy",new JSONObject().put("sku","festival").put("price",price),true));
                        next.online=true;main.post(()->{model=next;game.refreshModel(next);sounds.hit("reward");d.dismiss();});
                    }catch(Exception e){main.post(()->{claim.setEnabled(true);toast(e.getMessage());});}});
                });
            });
        }catch(Exception e){main.post(()->note.setText("پیشنهادها دریافت نشد"));}});
    }
    private void equipment(Dialog d,LinearLayout body){
        if(!model.online)return;
        Button banner=gameButton("درفش سپاه • قدرت حمله ۱۲٪ بیشتر • ۴۰ الماس",0xff86511e);
        banner.setEnabled(false);body.addView(banner,lp(-1,dp(52),0,dp(8)));
        io.execute(()->{try{
            boolean owned=api.shop().optBoolean("gear");
            main.post(()->{if(owned)banner.setText("درفش سپاه • فعال");else banner.setEnabled(true);});
        }catch(Exception ignored){}});
        banner.setOnClickListener(v->{
            banner.setEnabled(false);
            io.execute(()->{try{
                GameModel next=GameModel.from(api.buy("banner"));next.online=true;
                main.post(()->{model=next;game.refreshModel(next);d.dismiss();toast("درفش فعال شد");});
            }catch(Exception e){main.post(()->{banner.setEnabled(true);toast(e.getMessage());});}});
        });
    }
    private boolean returning;
    private String pendingKey(){return "purchase:"+NativeBridge.serverBase()+":"+model.playerId;}
    private void realShop(Dialog d,LinearLayout body){
        if(!model.online){
            Button login=gameButton("برای خرید ریالی وارد حساب شو",0xff196473);
            login.setOnClickListener(v->{d.dismiss();main.removeCallbacks(offlineProduction);showEntry();});
            body.addView(login,lp(-1,dp(48),0,dp(8)));return;
        }
        LinearLayout offers=new LinearLayout(this);offers.setOrientation(LinearLayout.VERTICAL);
        body.addView(offers);
        TextView status=label("دریافت قیمت‌ها…",13,Color.WHITE,Gravity.CENTER);
        offers.addView(status);
        if(getPreferences(0).contains(pendingKey())){
            Button check=gameButton("پیگیری پرداخت قبلی",0xff347777);
            check.setOnClickListener(v->checkPayment());offers.addView(check);
        }
        io.execute(()->{try{
            JSONObject prices=api.shop().getJSONObject("prices");
            main.post(()->{
                if(!d.isShowing())return;
                status.setText(prices.length()==0?"خرید ریالی غیرفعال است":"خرید ریالی • زرین‌پال");
                String[] ids={"diamonds","harvest"};
                for(String id:ids)if(prices.has(id)){
                    String name=id.equals("diamonds")?"۱۰۰ الماس":"۱۰٬۰۰۰ طلا و ۱۰٬۰۰۰ اکسیر";
                    long amount=prices.optLong(id);
                    Button offer=gameButton(name+" • "+String.format(Locale.US,"%,d",amount)+" ریال",0xff176957);
                    chestIcon(offer,id.equals("diamonds")?1:0);
                    offers.addView(offer,lp(-1,dp(55),dp(4),dp(6)));
                    offer.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(name)
                        .setMessage("پرداخت "+amount+" ریال با زرین‌پال؟")
                        .setNegativeButton("انصراف",null).setPositiveButton("رفتن به درگاه",(dialog,w)->{
                            offer.setEnabled(false);beginPayment(d,id,amount,offer);
                        }).show());
                }
            });
        }catch(Exception e){main.post(()->status.setText("قیمت‌ها دریافت نشد"));}});
    }
    private void beginPayment(Dialog d,String sku,long amount,Button b){
        String key=pendingKey();
        io.execute(()->{try{
            JSONObject order=api.payment(sku,amount);
            String link=order.getString("url");
            if(!link.matches("https://www[.]zarinpal[.]com/pg/StartPay/[A-Za-z0-9]{36}"))throw new Exception();
            getPreferences(0).edit().putString(key,order.getString("order")).commit();
            main.post(()->{
                try{
                    returning=true;d.dismiss();
                    startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(link)));
                }catch(Exception e){returning=false;toast("مرورگر در دسترس نیست");}
            });
        }catch(Exception e){main.post(()->{b.setEnabled(true);toast("سفارش ایجاد نشد؛ قیمت را دوباره بررسی کن");});}});
    }
    private void checkPayment(){
        if(model==null||!model.online)return;
        String key=pendingKey(),id=getPreferences(0).getString(key,null);
        if(id==null)return;
        io.execute(()->{try{
            JSONObject receipt=api.verifyOrder(id);
            if(!receipt.optBoolean("paid"))return;
            GameModel updated=api.state();
            main.post(()->{
                if(model==null||!model.online||!key.equals(pendingKey()))return;
                if(id.equals(getPreferences(0).getString(key,null)))getPreferences(0).edit().remove(key).apply();
                model=updated;game.refreshModel(updated);sounds.hit("reward");
                toast("خرید ثبت شد • "+receipt.optString("ref"));
            });
        }catch(Exception e){main.post(()->toast("پرداخت تأیید نشد؛ پیگیری از فروشگاه"));}});
    }
    private final String[] kings={"کوروش کبیر","شاپور دوم ساسانی","نادرشاه افشار"};
    private void legends(){
        Dialog d=panelDialog("گنجینهٔ شاهان");
        LinearLayout list=panelBody(d);
        int missing=3-Integer.bitCount(model.kings);
        String[] powers={"۱۰٪ افزایش قدرت حمله","۱۲٪ کاهش آسیب دریافتی","۱۲٪ افزایش سرعت حرکت"};
        LinearLayout row=new LinearLayout(this);
        for(int i=0;i<3;i++){
            boolean owned=(model.kings&(1<<i))!=0;
            LinearLayout col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);
            ImageView image=new ImageView(this);image.setImageBitmap(packs.king(i));
            col.addView(image,lp(-1,dp(91),0,0));
            col.addView(label(kings[i],13,0xffffdc82,Gravity.CENTER));
            col.addView(label(powers[i],11,Color.WHITE,Gravity.CENTER));
            col.addView(label(owned?"فعال":"شانس ۱ از "+missing,11,0xff8ff5d4,Gravity.CENTER));
            row.addView(col,new LinearLayout.LayoutParams(0,-2,1));
        }
        list.addView(row);
        int cost=model.kings==0?75:100;
        Button buy=gameButton(missing==0?"مجموعه کامل شد":"پک بدون تکرار • "+cost+" الماس از "+model.gems,0xffb87524);
        chestIcon(buy,missing==0?3:2);buy.setEnabled(missing>0);
        list.addView(buy,lp(-1,dp(48),dp(8),0));
        buy.setOnClickListener(v->{
            if(model.gems<cost){toast("الماس کافی نیست");return;}
            buy.setEnabled(false);
            if(model.online){
                io.execute(()->{try{
                    JSONObject receipt=api.buy("legends");
                    GameModel next=GameModel.from(receipt);next.online=true;
                    int reward=receipt.getInt("reward");
                    main.post(()->{model=next;game.refreshModel(next);reveal(d,reward);});
                }catch(Exception e){main.post(()->{buy.setEnabled(true);toast(e.getMessage());});}});
            }else{
                ArrayList<Integer> available=new ArrayList<>();
                for(int bit=1;bit<=4;bit*=2)if((model.kings&bit)==0)available.add(bit);
                int reward=available.get(new java.security.SecureRandom().nextInt(available.size()));
                if(!model.spend("gems",cost))return;
                model.kings|=reward;offline.save(model);game.invalidate();reveal(d,reward);
            }
        });
        d.show();
    }
    private void chestIcon(Button b,int index){
        BitmapDrawable icon=new BitmapDrawable(getResources(),packs.chest(index));
        icon.setBounds(0,0,dp(42),dp(42));b.setCompoundDrawables(icon,null,null,null);
    }
    private void reveal(Dialog d,int reward){
        d.dismiss();
        int i=Integer.numberOfTrailingZeros(reward);
        Dialog win=panelDialog("گنجینهٔ شاهان");
        LinearLayout body=panelBody(win);
        int height=Math.min(dp(190),getResources().getDisplayMetrics().heightPixels/3);
        FrameLayout stage=new FrameLayout(this);
        ImageView chest=new ImageView(this);chest.setImageBitmap(packs.chest(2));
        stage.addView(chest,new FrameLayout.LayoutParams(height,height,Gravity.CENTER));
        ImageView[] lights=new ImageView[10];
        for(int j=0;j<lights.length;j++){
            lights[j]=new ImageView(this);lights[j].setImageBitmap(packs.ui("star"));
            stage.addView(lights[j],new FrameLayout.LayoutParams(height/7,height/7,Gravity.CENTER));
        }
        body.addView(stage,lp(-1,height,0,0));
        TextView prize=label("گشودن گنجینه…",16,0xffffda82,Gravity.CENTER);
        body.addView(prize);
        android.animation.ValueAnimator spin=android.animation.ValueAnimator.ofFloat(0,1);
        spin.setDuration(2400);spin.setInterpolator(new LinearInterpolator());
        spin.addUpdateListener(anim->{
            float t=(float)anim.getAnimatedValue();
            double phase=1-Math.pow(1-t,3);
            float scale=t<.71f?.72f+.2f*t:t<.82f?1f:.94f;
            chest.setScaleX(scale);chest.setScaleY(scale);
            chest.setRotation(t<.71f?(float)(8*Math.sin(t*56)):0);
            for(int j=0;j<lights.length;j++){
                double angle=phase*16+j*Math.PI/5;
                lights[j].setTranslationX((float)Math.cos(angle)*height*.69f);
                lights[j].setTranslationY((float)Math.sin(angle)*height*.41f);
                lights[j].setAlpha((float)(.65+.35*Math.cos(angle*2)));
            }
            if(t>=.82f){
                if(chest.getTag()==null){chest.setTag(i);sounds.hit("reward");}
                chest.setImageBitmap(packs.king(i));prize.setText(kings[i]);
            }else if(t>=.71f)chest.setImageBitmap(packs.chest(3));
        });
        win.setOnDismissListener(v->spin.cancel());win.show();spin.start();
    }
    @Override public void army(){
        boolean built=false;
        for(GameModel.Building b:model.buildings)if("barracks".equals(b.id))built=true;
        if(!built||!model.available("barracks")){game.showToast("نخست در بازار سربازخانه بساز");return;}
        Dialog d=panelDialog("سربازخانه • آموزش سپاه");LinearLayout body=panelBody(d);
        room(d,body,"barracks");
        body.addView(label("اکسیر "+model.elixir+"     الماس "+model.gems,14,0xffffdf93,Gravity.CENTER));
        int level=model.levelOf("barracks");
        for(GameCatalog.UnitSpec u:GameCatalog.UNITS){
            if(Arrays.asList(GameModel.royals).contains(u.id))continue;
            int gate=NativeBridge.unlock(u.id);
            boolean locked=level<gate;
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(round(0xdc102e3b,dp(14),0xffbe9854));
            ImageView image=new ImageView(this);image.setImageBitmap(packs.unit(u.id));
            row.addView(image,lp(dp(76),dp(84),0,0));
            LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.VERTICAL);
            actions.addView(label(u.name+"  ×"+model.units.getOrDefault(u.id,0),14,0xffffdc90,Gravity.CENTER));
            if(locked)actions.addView(label("باز شدن در سطح "+gate,13,Color.WHITE,Gravity.CENTER));
            else{
                LinearLayout controls=new LinearLayout(this);
                Button less=gameButton("−",0xff394f58),more=gameButton("+",0xff246772),train=gameButton("",0xff23755d);
                int[] qty={1};
                Runnable update=()->train.setText(qty[0]+" نفر • "+(u.cost*qty[0])+" "+GameCatalog.currencyName(u.currency));
                update.run();
                less.setOnClickListener(v->{qty[0]=Math.max(1,qty[0]-1);update.run();});
                more.setOnClickListener(v->{qty[0]=Math.min(NativeBridge.batch(level),qty[0]+1);update.run();});
                controls.addView(less,lp(dp(38),dp(48),0,0));
                controls.addView(train,new LinearLayout.LayoutParams(0,dp(48),1));
                controls.addView(more,lp(dp(38),dp(48),0,0));actions.addView(controls);
                train.setOnClickListener(v->{
                    int n=qty[0];train.setEnabled(false);
                    if(model.online)io.execute(()->{try{
                        GameModel fresh=GameModel.from(api.train(u.id,n));fresh.online=true;
                        main.post(()->{model=fresh;game.refreshModel(fresh);d.dismiss();army();});
                    }catch(Exception e){main.post(()->{train.setEnabled(true);toast(e.getMessage());});}});
                    else if(model.spend(u.currency,n*u.cost)){
                        model.units.put(u.id,model.units.getOrDefault(u.id,0)+n);model.gainXp(4*n);
                        offline.save(model);game.invalidate();d.dismiss();army();
                    }else{toast("منابع کافی نیست");train.setEnabled(true);}
                });
            }
            row.addView(actions,new LinearLayout.LayoutParams(0,-2,1));
            body.addView(row,lp(-1,dp(96),0,dp(8)));
        }
        d.show();
    }
    @Override public void hall(){
        Dialog d=panelDialog("تالار شاهان");LinearLayout list=panelBody(d);
        String[] powers={"ضربهٔ شاهانه","درمان دسته‌جمعی","باران تیر"};
        for(int i=0;i<3;i++){
            String id=GameModel.royals[i];int rank=model.ranks.getOrDefault(id,1);
            int cost=NativeBridge.rule(25,id,rank);boolean owned=(model.kings&(1<<i))!=0;
            Button b=gameButton(kings[i]+" • "+powers[i]+"\n"+(owned?"سطح "+rank+(cost>0?" • ارتقا "+cost+" طلا":" • کامل"):"هنوز آزاد نشده"),owned?0xff215c68:0xff4c4755);
            BitmapDrawable portrait=new BitmapDrawable(getResources(),packs.king(i));
            portrait.setBounds(0,0,dp(65),dp(72));b.setCompoundDrawables(portrait,null,null,null);
            b.setEnabled(owned&&cost>0&&model.gold>=cost);
            b.setOnClickListener(v->change(d,"heroes/upgrade",id,cost,()->{if(model.spend("gold",cost))model.ranks.put(id,rank+1);}));
            list.addView(b,lp(-1,dp(82),0,dp(7)));
        }
        Button more=gameButton("گنجینهٔ شاهان",0xff95621c);more.setOnClickListener(v->{d.dismiss();legends();});
        list.addView(more,lp(-1,dp(52),0,0));d.show();
    }
    @Override public void clan(){Dialog d=panelDialog(model.clanName==null?"کلن":"کلن • "+model.clanName);LinearLayout body=panelBody(d);if(model.clanName!=null){body.addView(label("["+model.clanTag+"]\nفرمانده کلن و چت کلن از پنل چت در دسترس است.",14,Color.WHITE,Gravity.RIGHT));Button chat=gameButton("باز کردن چت کلن",0xff3a7a96);body.addView(chat,lp(-1,dp(50),dp(14),0));chat.setOnClickListener(v->{d.dismiss();showChat("clan");});}else if(!model.online){body.addView(label("ساخت کلن به اتصال آنلاین نیاز دارد.",14,Color.WHITE,Gravity.CENTER));}else{EditText name=field("نام کلن",false),tag=field("تگ کلن",false);body.addView(name,lp(-1,dp(48),0,dp(8)));body.addView(tag,lp(-1,dp(48),0,dp(8)));Button create=gameButton("ساخت کلن",0xffd18431);body.addView(create,lp(-1,dp(50),0,0));
        Button join=gameButton("پیوستن با تگ خاندان",0xff24716e);body.addView(join,lp(-1,dp(48),dp(7),0));
        join.setOnClickListener(v->{
            String key=tag.getText().toString().trim().toUpperCase(Locale.ROOT);
            io.execute(()->{try{
                GameModel next=GameModel.from(api.request("POST","/api/v1/clans/join",new JSONObject().put("tag",key),true));
                next.online=true;main.post(()->{d.dismiss();model=next;game.refreshModel(next);showChat("clan");});
            }catch(Exception ex){main.post(()->toast(ex.getMessage()));}});
        });create.setOnClickListener(v->io.execute(()->{try{JSONObject r=api.createClan(name.getText().toString().trim(),tag.getText().toString().trim().toUpperCase(Locale.ROOT));GameModel fresh=api.state();fresh.online=true;main.post(()->{d.dismiss();model=fresh;launch(model);});}catch(Exception ex){main.post(()->toast(ex.getMessage()));}}));}d.show();}
    @Override public void chat(){showChat("global");}
    private void showChat(String scope){
        if(!model.online){toast("برای گفتگو وارد حساب شو");return;}
        boolean clan=scope.equals("clan");
        if(clan&&model.clanName==null){toast("ابتدا عضو یک خاندان شو");return;}
        Dialog d=new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(clan?0xf60a3639:0xf50c2136);
        root.setPadding(dp(13),dp(10),dp(13),dp(10));
        Button close=gameButton((clan?"خاندان • "+model.clanName:"گفتگوی جهانی")+"     ×",clan?0xff287065:0xff385f89);
        root.addView(close,lp(-1,dp(40),0,0));close.setOnClickListener(v->d.dismiss());
        ScrollView scroll=new ScrollView(this);
        LinearLayout messages=new LinearLayout(this);messages.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(messages);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=new LinearLayout(this);
        EditText input=field(clan?"پیام برای خاندان":"پیام عمومی",false);
        Button send=gameButton("ارسال",0xffba7027);
        bar.addView(input,new LinearLayout.LayoutParams(0,dp(45),1));bar.addView(send,lp(dp(76),dp(45),0,0));
        root.addView(bar);
        d.setContentView(root);d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.getWindow().setGravity(Gravity.LEFT);
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        Runnable poll=new Runnable(){
            long last;
            public void run(){
                if(!d.isShowing())return;
                io.execute(()->{
                    try{
                        JSONArray lines=api.chat(scope,0).getJSONArray("messages");
                        main.post(()->{
                            if(!d.isShowing())return;
                            if(last==0&&lines.length()==0){
                                messages.removeAllViews();messages.addView(label("اولین پیام را بنویس",13,Color.WHITE,Gravity.CENTER));
                            }
                            boolean bottom=!scroll.canScrollVertically(1);
                            for(int i=0;i<lines.length();i++){
                                JSONObject m=lines.optJSONObject(i);long id=m.optLong("id");
                                if(id<=last)continue;
                                if(last==0)messages.removeAllViews();last=id;
                                String who=m.optString("username");
                                TextView author=label(who+"  ‹",14,who.equals(model.username)?0xffffd66b:0xff70ecda,Gravity.RIGHT|Gravity.CENTER_VERTICAL);
                                author.setMinHeight(dp(36));
                                int playerId=m.optInt("playerId");
                                author.setOnClickListener(v->publicPlayer(d,playerId));
                                messages.addView(author,lp(-1,-2,dp(6),0));
                                messages.addView(label(ProfanityFilter.clean(m.optString("message")),14,Color.WHITE,Gravity.RIGHT));
                                while(messages.getChildCount()>120){messages.removeViewAt(0);messages.removeViewAt(0);}
                            }
                            if(bottom)scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
                        });
                    }catch(Exception ignored){}
                    main.post(()->{if(d.isShowing()){main.removeCallbacks(this);main.postDelayed(this,4500);}});
                });
            }
        };
        send.setOnClickListener(v->{
            String raw=input.getText().toString().trim();
            if(raw.isEmpty()||raw.length()>400){toast("پیام باید بین ۱ تا ۴۰۰ نویسه باشد");return;}
            send.setEnabled(false);
            io.execute(()->{try{api.sendChat(scope,raw);main.post(()->{input.setText("");poll.run();});}
                catch(Exception ex){main.post(()->toast(ex.getMessage()));}
                finally{main.post(()->send.setEnabled(true));}});
        });
        d.setOnDismissListener(x->main.removeCallbacks(poll));
        d.show();d.getWindow().setLayout(Math.min(dp(460),(int)(getResources().getDisplayMetrics().widthPixels*.58f)),-1);
        poll.run();
    }
    @Override public void profile(){Dialog d=panelDialog("پروفایل فرمانده");LinearLayout body=panelBody(d);String info=playerName+"\n#"+(model.playerId>0?model.playerId:"OFFLINE")+"\n\nسطح "+model.level+"   •   تالار "+model.townHallLevel+"\n"+model.rank()+"   •   "+model.points+" امتیاز\n\nافتخارات\n★ فرمانده قلمرو\n★ "+(model.tutorialDone?"آموزش کامل":"تازه‌وارد")+"\n★ "+(model.clanName==null?"بدون کلن":"عضو "+model.clanName)+"\n\nسازندگان: IrAutoX / DeathAmir\nDrayvenEngine: "+NativeBridge.version()+"\n"+"Java";body.addView(label(info,14,Color.WHITE,Gravity.RIGHT),lp(-1,-2,0,dp(14)));Button settings=gameButton("تنظیمات حساب و امنیت",0xff3a7a96);body.addView(settings,lp(-1,dp(50),0,0));settings.setOnClickListener(v->{d.dismiss();settings();});d.show();}
    private void settings(){Dialog d=panelDialog("تنظیمات و امنیت");LinearLayout body=panelBody(d);body.addView(label("حساب خود را لینک کن و تایید دو مرحله‌ای TOTP را فعال کن.",12,0xffc6d5d9,Gravity.RIGHT),lp(-1,-2,0,dp(12)));Button link=gameButton(model.online?"لینک / بروزرسانی حساب":"ورود یا ساخت حساب",0xff3a7a96),totp=gameButton("فعال‌سازی تایید دو مرحله‌ای",0xff54865a),logout=gameButton("خروج از حساب",0xff934b4b);Button update=gameButton("به‌روزرسانی تصویرها",0xff23556a);update.setOnClickListener(v->{d.dismiss();checkUpdate();});Button audio=gameButton("قطع یا پخش صدا",0xff24716e);
        audio.setOnClickListener(v->toast(sounds.toggle()?"صدا روشن شد":"صدا خاموش شد"));body.addView(audio,lp(-1,dp(46),0,dp(7)));
        body.addView(update,lp(-1,dp(48),0,dp(8)));body.addView(link,lp(-1,dp(50),0,dp(8)));body.addView(totp,lp(-1,dp(50),0,dp(8)));body.addView(logout,lp(-1,dp(50),0,0));link.setOnClickListener(v->{if(model.online)accountLink(d);else{d.dismiss();main.removeCallbacks(offlineProduction);showEntry();}});totp.setOnClickListener(v->totpSetup(d));logout.setOnClickListener(v->{main.removeCallbacks(onlineRefresh);model.online=false;api.clear();d.dismiss();showEntry();});d.show();}
    private void accountLink(Dialog parent){if(!model.online){toast("به حساب آنلاین نیاز دارد");return;}Dialog d=panelDialog("لینک حساب");LinearLayout b=panelBody(d);EditText email=field("ایمیل",false),pass=field("رمز عبور",true);b.addView(email,lp(-1,dp(48),0,dp(8)));b.addView(pass,lp(-1,dp(48),0,dp(8)));Button go=gameButton("ذخیره",0xffd18431);b.addView(go,lp(-1,dp(50),0,0));go.setOnClickListener(v->io.execute(()->{try{api.linkAccount(email.getText().toString().trim(),pass.getText().toString());main.post(()->{d.dismiss();toast("حساب لینک شد");});}catch(Exception ex){main.post(()->toast(ex.getMessage()));}}));d.show();}
    private void totpSetup(Dialog parent){if(!model.online){toast("به حساب آنلاین نیاز دارد");return;}io.execute(()->{try{JSONObject begin=api.beginTotp();String secret=begin.optString("secret");main.post(()->{Dialog d=panelDialog("TOTP دو مرحله‌ای");LinearLayout b=panelBody(d);b.addView(label("این کلید را در Google Authenticator / Aegis اضافه کن:\n"+secret,12,Color.WHITE,Gravity.CENTER),lp(-1,-2,0,dp(12)));EditText otp=field("کد ۶ رقمی",false);otp.setInputType(InputType.TYPE_CLASS_NUMBER);b.addView(otp,lp(-1,dp(48),0,dp(8)));Button go=gameButton("تایید و فعال‌سازی",0xff54865a);b.addView(go,lp(-1,dp(50),0,0));go.setOnClickListener(v->io.execute(()->{try{api.confirmTotp(otp.getText().toString());main.post(()->{d.dismiss();toast("تایید دو مرحله‌ای فعال شد");});}catch(Exception ex){main.post(()->toast(ex.getMessage()));}}));d.show();});}catch(Exception ex){main.post(()->toast(ex.getMessage()));}});}
    private int campaign;
    @Override public void attack(){
        Dialog d=panelDialog("تالار جنگ");
        LinearLayout list=panelBody(d);
        ImageView art=new ImageView(this);art.setScaleType(ImageView.ScaleType.CENTER_CROP);art.setImageBitmap(packs.image("war"));
        list.addView(art,lp(-1,Math.min(dp(200),getResources().getDisplayMetrics().heightPixels/3),0,dp(8)));
        LinearLayout row=new LinearLayout(this);row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        Button demons=gameButton("نبرد دیوها • "+model.cleared+"/20",0xff873147);
        Button pvp=gameButton(model.raidNotice.isEmpty()?"حمله به بازیکنان":"انتقام",0xff146572);
        row.addView(demons,new LinearLayout.LayoutParams(0,dp(54),1));row.addView(pvp,new LinearLayout.LayoutParams(0,dp(54),1));
        list.addView(row);
        demons.setOnClickListener(v->{d.dismiss();stages();});
        pvp.setOnClickListener(v->{if(!model.online){toast("برای نبرد با بازیکنان وارد حساب شو");return;}d.dismiss();raid(0);});
        d.show();
    }
    private void stages(){
        Dialog d=panelDialog("دژهای دیوها • ۲۰ مرحله");
        LinearLayout list=panelBody(d);
        for(int row=0;row<5;row++){
            LinearLayout strip=new LinearLayout(this);
            for(int col=0;col<4;col++){
                int n=row*4+col+1;boolean locked=n>model.cleared+1;
                Button b=gameButton("دژ "+n+(locked?" • قفل":n<=model.cleared?" ✓":""),locked?0xff363947:n<=model.cleared?0xff126457:0xffa44528);
                b.setEnabled(!locked);b.setOnClickListener(v->{d.dismiss();raid(n);});
                LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,dp(56),1);cell.setMargins(dp(2),dp(3),dp(2),dp(3));strip.addView(b,cell);
            }
            list.addView(strip);
        }
        d.show();
    }
    private void raid(int stage){
        int count=model.available("hall")?Integer.bitCount(model.kings):0;
        for(int n:model.units.values())count+=n;
        if(count<=0){toast("ابتدا نیرو آموزش بده");army();return;}
        campaign=stage;
        if(!model.online){
            try{
                JSONArray base=new JSONArray();
                String[] types={"","townhall","cannon","archertower","mortar","wall"};
                for(int i=1;i<=64;i++){
                    double[] v=NativeBridge.stage(stage,i);if(v[0]==0)break;
                    base.put(new JSONObject().put("definitionId",types[(int)v[0]]).put("x",(int)v[1]).put("y",(int)v[2]).put("level",(int)v[3]));
                }
                model.mobilize();
                startBattle(new JSONObject().put("stage",stage).put("defender",new JSONObject().put("state",new JSONObject().put("buildings",base))));
            }catch(Exception e){toast("مرحله بارگذاری نشد");}
            return;
        }
        io.execute(()->{try{
            JSONObject match=api.request("POST","/api/v1/battle/matchmake",new JSONObject().put("stage",stage),true);
            main.post(()->{activeMatchId=match.optString("matchId");activeMatch=match;startBattle(match);});
        }catch(Exception e){main.post(()->toast("نبرد در دسترس نیست • "+e.getMessage()));}});
    }
    private GameModel raidCopy(){
        GameModel copy=new GameModel();copy.online=true;copy.level=model.level;copy.ranks.putAll(model.ranks);copy.units.putAll(model.units);
        JSONObject deployed=activeMatch.optJSONObject("heroes");
        if(deployed!=null)for(String key:GameModel.royals)copy.units.put(key,deployed.optInt(key));
        return copy;
    }
    private void startBattle(JSONObject match){sounds.scene(true);main.removeCallbacks(offlineProduction);main.removeCallbacks(onlineRefresh);BattleView battle=new BattleView(this,model.online?raidCopy():model,packs,playerName,match,(gold,elixir,stars,destruction)->finishBattle(gold,elixir,stars,destruction));setContentView(battle);}
    void cancelRaid(){activeMatchId=null;activeMatch=null;launch(model);}
    void resolveRaid(BattleView battle,JSONArray commands){
        io.execute(()->{try{
            JSONObject report=api.finishBattle(activeMatchId,commands);
            GameModel authoritative=GameModel.from(report);authoritative.online=true;
            main.post(()->{model=authoritative;battle.play(report);});
        }catch(Exception e){main.post(()->{cancelRaid();toast("نبرد ثبت نشد؛ وضعیت را دوباره بررسی کن");});}});
    }
    private void finishBattle(int localGold,int localElixir,int stars,int destruction){
        if(model.online){cancelRaid();game.showToast("نتیجه از سرور دریافت شد");}
        else{if(stars>0)model.cleared=Math.max(model.cleared,campaign);for(String k:GameModel.royals)model.units.put(k,0);model.gold=Math.min(9_999_999,model.gold+localGold);model.elixir=Math.min(9_999_999,model.elixir+localElixir);model.gainXp(20+destruction+stars*20);model.points=Math.max(0,model.points+(stars*24+destruction/5-15));offline.save(model);launch(model);}}
    @Override public void dirty(String toast){savePending=true;if(toast!=null&&game!=null)game.showToast(toast);if(!model.online)offline.save(model);}

    private void publicPlayer(Dialog chat,int id){
        if(id<=0){toast("سرور را به‌روز کنید");return;}
        io.execute(()->{try{
            JSONObject info=api.player(id).getJSONObject("player");
            main.post(()->{
                if(!chat.isShowing())return;
                Dialog card=panelDialog("پروفایل • "+info.optString("username"));
                LinearLayout list=panelBody(card);
                String clan=info.optString("clan");
                String[] fields={"سطح "+info.optInt("level")+"     •     امتیاز "+info.optInt("points"),
                    "کاخ سطح "+info.optInt("hall"),clan.isEmpty()?"بدون کلن":"کلن "+clan};
                for(String field:fields)list.addView(label(field,15,0xffffdf93,Gravity.CENTER),lp(-1,-2,dp(6),dp(6)));
                for(int j=0;j<3;j++)if((info.optInt("kings")&(1<<j))!=0)
                    list.addView(label(kings[j],14,0xff85e5db,Gravity.CENTER));
                card.show();
            });
        }catch(Exception e){main.post(()->toast("پروفایل در دسترس نیست"));}});
    }
    private Dialog panelDialog(String title){if(currentPanel!=null&&currentPanel.isShowing())currentPanel.dismiss();Dialog d=new Dialog(this);d.requestWindowFeature(Window.FEATURE_NO_TITLE);LinearLayout shell=new LinearLayout(this);shell.setOrientation(LinearLayout.VERTICAL);shell.setPadding(dp(14),dp(10),dp(14),dp(12));shell.setBackground(royalPanel());LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);TextView t=titleLabel(title,20,0xffffd06b,Gravity.RIGHT);Button close=gameButton("×",0xff874444);ImageView crest=new ImageView(this);
        String mark=title.startsWith("بازار")?"shop":title.startsWith("ارتش")?"army":title.startsWith("پروفایل")?"profile":
            title.startsWith("کلن")?"clan":title.startsWith("چت")?"chat":title.startsWith("آموزش")?"scroll":
            title.startsWith("تنظیمات")?"settings":"shield";
        crest.setImageBitmap(packs.ui(mark));
        head.addView(crest,lp(dp(42),dp(42),0,0));
        t.setPadding(dp(10),0,dp(10),0);
        fit(t,20);head.addView(t,new LinearLayout.LayoutParams(0,dp(48),1));head.addView(close,new LinearLayout.LayoutParams(dp(58),dp(48)));shell.addView(head);ScrollView scroll=new ScrollView(this);LinearLayout body=new LinearLayout(this);body.setId(0x147711);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(8),dp(10),dp(8),dp(6));scroll.addView(body);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));d.setContentView(shell);Window w=d.getWindow();if(w!=null){w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setLayout(Math.min(dp(670),(int)(getResources().getDisplayMetrics().widthPixels*.90f)),Math.min(dp(580),(int)(getResources().getDisplayMetrics().heightPixels*.92f)));w.setGravity(Gravity.CENTER);}close.setOnClickListener(v->d.dismiss());currentPanel=d;d.setOnShowListener(v->d.getWindow().getDecorView().setSystemUiVisibility(5894));return d;}
    private LinearLayout panelBody(Dialog d){return d.findViewById(0x147711);}
    private LinearLayout card(){LinearLayout c=new LinearLayout(this);c.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(dp(29),dp(36),dp(29),dp(33));c.setBackground(royalPanel());return c;}
    private EditText field(String hint,boolean password){EditText e=new EditText(this);e.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);e.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);e.setTypeface(vazir);e.setHint(hint);e.setHintTextColor(0xff829ba3);e.setTextColor(Color.WHITE);e.setSingleLine(true);e.setTextSize(13);e.setPadding(dp(16),0,dp(16),0);e.setBackground(round(0xff10222a,dp(13),0x554d7580));e.setInputType(password?InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_CLASS_TEXT);return e;}
    private Drawable panelSkin(int cell){
        BitmapDrawable frame=new BitmapDrawable(getResources(),packs.panel(cell));
        frame.setGravity(Gravity.FILL);
        return new LayerDrawable(new Drawable[]{royalPanel(),frame});
    }
    private GradientDrawable royalPanel(){
        GradientDrawable panel=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xfa164d56,0xfc102c3b,0xfc0c1929});
        panel.setCornerRadius(dp(18));
        panel.setStroke(dp(2),0xffd6a855);
        return panel;
    }
    private void fit(TextView t,int max){
        t.setMaxLines(2);t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if(Build.VERSION.SDK_INT>=26)t.setAutoSizeTextTypeUniformWithConfiguration(9,max,1,android.util.TypedValue.COMPLEX_UNIT_SP);
    }
    private Button gameButton(String text,int color){
        Button b=new Button(this);
        b.setTypeface(vazir);
        b.setText(text);
        b.setTextSize(12);
        b.setTextColor(0xfffff4d5);
        b.setAllCaps(false);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);fit(b,14);
        b.setPadding(dp(9),0,dp(9),0);
        b.setShadowLayer(2,0,2,0xaa08151a);
        int base=color==0xff344d58?0xff185565:color;
        int dark=Color.rgb(Color.red(base)*5/9,Color.green(base)*5/9,Color.blue(base)*5/9);
        GradientDrawable face=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{base,dark});
        face.setCornerRadius(dp(11));
        face.setStroke(dp(1),0xffc09454);
        b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x66ffeabc),face,null));
        String mark=text.equals("ورود به حساب")?"profile":text.equals("شروع فرمانده جدید")?"shield":
            text.equals("بازی آفلاین")?"fire":text.startsWith("تنظیمات")||text.startsWith("سرور")?"settings":
            text.startsWith("شاهین")?"eagle":text.equals("به‌روزرسانی تصویرها")?"scroll":null;
        if(mark!=null&&packs!=null){
            BitmapDrawable icon=new BitmapDrawable(getResources(),packs.ui(mark));
            icon.setBounds(0,0,dp(32),dp(32));
            b.setCompoundDrawables(icon,null,null,null);
        }
        return b;
    }
    private TextView label(String text,int size,int color,int gravity){TextView t=new TextView(this);t.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);t.setTextDirection(View.TEXT_DIRECTION_RTL);t.setTypeface(vazir);t.setText(text);t.setTextColor(color);t.setTextSize(size);t.setGravity(gravity);return t;}
    private TextView titleLabel(String text,int size,int color,int gravity){TextView t=label(text,size,color,gravity);t.setTypeface(magic);return t;}
    private GradientDrawable round(int fill,float radius,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(radius);if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    private LinearLayout.LayoutParams lp(int w,int h,int top,int bottom){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w,h);p.topMargin=top;p.bottomMargin=bottom;return p;}
    private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void fatal(Exception ex){FrameLayout r=authBackground();LinearLayout c=card();c.addView(titleLabel("طلوع عصر باستان",24,0xffffd06b,Gravity.CENTER),lp(-1,-2,0,dp(12)));c.addView(label("راه‌اندازی ناموفق بود:\n"+ex.getMessage(),13,Color.WHITE,Gravity.CENTER),lp(-1,-2,0,dp(16)));Button retry=gameButton("تلاش دوباره",0xffd18431);c.addView(retry,lp(-1,dp(52),0,0));retry.setOnClickListener(v->recreate());r.addView(c,new FrameLayout.LayoutParams(Math.min(dp(550),(int)(getResources().getDisplayMetrics().widthPixels*.60f)),-2,Gravity.CENTER));setContentView(r);}
    private GameModel refreshVillage;
    private void checkUpdate(){

        if(model!=null&&!model.online&&game!=null&&game.isAttachedToWindow()){refreshVillage=model;offline.save(model);}
        main.removeCallbacks(onlineRefresh);
        main.removeCallbacks(offlineProduction);
        showLoading();
    }
    private void entryCard(FrameLayout root,LinearLayout card,FrameLayout.LayoutParams cp){
        ScrollView scroll=new ScrollView(this);
        scroll.addView(card);
        root.addView(scroll,cp);
        Button net=gameButton("اتصال و آپدیت",0xff23556a);
        net.setOnClickListener(v->checkUpdate());

        root.addView(net,new FrameLayout.LayoutParams(dp(160),dp(46),Gravity.LEFT|Gravity.BOTTOM));
        setContentView(root);
    }
}
