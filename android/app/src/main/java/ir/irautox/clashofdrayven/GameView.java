package ir.irautox.clashofdrayven;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import java.util.*;

final class GameView extends View {
    interface Listener{
        void shop();
        void army();
        void builders();
        void hall();
        void attack();
        void clan();
        void profile();
        void chat();
        void moveBuilding(GameModel.Building b,int x,int y);
        void placeBuilding(GameCatalog.BuildingSpec s,int x,int y);
        void upgrade(GameModel.Building b);
        void dirty(String toast);
    }

    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadow=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF[] nav=new RectF[5];
    private final RectF chatButton=new RectF();
    private final RectF profileRect=new RectF();
    private final RectF builderRect=new RectF();

    private final RectF selectedRect=new RectF();

    private final Listener listener;
    private final PackManager packs;
    private final Typeface dry;
    private String playerName;
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;

    private GameModel model;
    private GameCatalog.BuildingSpec buildMode;
    private GameModel.Building selectedBuilding;

    private String toast="دهکده آماده است";
    private long toastUntil=System.currentTimeMillis()+2200;

    private float tileW=72f;
    private float tileH=36f;
    private float originX;
    private float originY;
    private float zoom=2.78f;
    private float panX=0f;
    private float panY=0f;

    private long pulseStart=System.currentTimeMillis();
    private boolean showBuildHint;
    private float touchDownX;
    private float touchDownY;

    GameView(
        Context c,
        GameModel m,
        PackManager packs,
        String playerName,
        Listener listener
    ){
        super(c);

        model=m;
        this.packs=packs;
        this.playerName=
            playerName==null||
            playerName.trim().isEmpty()
            ?"فرمانده"
            :playerName.trim();

        this.listener=listener;

        dry=packs.font();

        p.setTypeface(dry);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);

        shadow.setAntiAlias(true);
        shadow.setShadowLayer(
            14,
            0,
            5,
            0x70000000
        );

        setLayerType(
            View.LAYER_TYPE_NONE,
            null
        );

        setLayoutDirection(
            View.LAYOUT_DIRECTION_RTL
        );

        scaleDetector=
            new ScaleGestureDetector(
                c,
                new ScaleGestureDetector
                    .SimpleOnScaleGestureListener(){

                    @Override
                    public boolean onScale(
                        ScaleGestureDetector d
                    ){
                        zoom=Math.max(
                            1f,
                            Math.min(
                                4.4f,
                                zoom*d.getScaleFactor()
                            )
                        );

                        invalidate();
                        return true;
                    }
                }
            );

        gestureDetector=
            new GestureDetector(
                c,
                new GestureDetector
                    .SimpleOnGestureListener(){

                    @Override
                    public boolean onDown(
                        MotionEvent e
                    ){
                        touchDownX=e.getX();
                        touchDownY=e.getY();
                        return true;
                    }

                    @Override
                    public boolean onScroll(
                        MotionEvent e1,
                        MotionEvent e2,
                        float dx,
                        float dy
                    ){
                        if(scaleDetector.isInProgress())
                            return false;

                        if(
                            Math.abs(e2.getX()-touchDownX)<8&&
                            Math.abs(e2.getY()-touchDownY)<8
                        )
                            return false;

                        panX=Math.max(
                            -logicalWidth()*.38f,
                            Math.min(
                                logicalWidth()*.38f,
                                panX-dx/densityScale()
                            )
                        );

                        panY=Math.max(
                            -logicalHeight()*.25f,
                            Math.min(
                                logicalHeight()*.25f,
                                panY-dy/densityScale()
                            )
                        );

                        invalidate();

                        return true;
                    }

                    @Override
                    public boolean onSingleTapUp(
                        MotionEvent e
                    ){
                        return handleTap(
                            e.getX()/densityScale(),
                            e.getY()/densityScale()
                        );
                    }
                }
            );
    }

    void refreshModel(GameModel fresh){
        if(fresh==null)return;

        model=fresh;

        if(fresh.username!=null&&
            !fresh.username.trim().isEmpty())
            playerName=fresh.username.trim();

        if(selectedBuilding!=null){
            GameModel.Building replacement=
                model.at(
                    selectedBuilding.x,
                    selectedBuilding.y
                );

            selectedBuilding=replacement;
        }

        invalidate();
    }

    void selectBuilding(
        GameCatalog.BuildingSpec s
    ){
        buildMode=s;
        selectedBuilding=null;
        showBuildHint=true;

        showToast(
            "محل ساخت "+s.name+
            " را روی زمین انتخاب کن"
        );

        invalidate();
    }

    void showToast(String s){
        toast=s==null?"":s;
        toastUntil=
            System.currentTimeMillis()+3200;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c){
        super.onDraw(c);c.scale(densityScale(),densityScale());

        int w=logicalWidth();
        int h=logicalHeight();

        originX=w*.50f;
        tileW=Math.min(w*.041f,h*.069f);
        tileH=tileW*.5f;
        originY=h*.49f-9.5f*tileH;
        float limitX=w*(.62f*zoom-.5f),limitY=h*(.60f*zoom-.50f);
        panX=Math.max(-limitX,Math.min(limitX,panX));
        panY=Math.max(-limitY,Math.min(limitY,panY));

        c.save();

        c.translate(
            panX,
            panY
        );

        c.scale(
            zoom,
            zoom,
            w*.5f,
            h*.46f
        );

        drawWorldBackground(c,w,h);
        if(buildMode!=null||selectedBuilding!=null){
            drawGround(c);
            drawGrid(c);
        }
        drawWallLinks(c);
        drawBuildings(c);
        patrol(c);
        if(raid!=null)drawRaid(c);

        c.restore();

        drawTopHud(c,w,h);
        drawResources(c,w);
        drawBuilderPanel(c,w,h);
        drawSideButtons(c,w,h);
        drawBottomBar(c,w,h);

        if(buildMode!=null)
            drawBuildHint(
                c,
                w,
                "ساخت "+
                buildMode.name+
                " • "+
                buildMode.cost+
                " "+
                GameCatalog.currencyName(
                    buildMode.currency
                )
            );
        else if(selectedBuilding!=null)
            drawBuildingPanel(c,w,h);

        if(
            System.currentTimeMillis()<toastUntil
        )
            drawToast(c,w,h);

        if(raid!=null)postInvalidateOnAnimation();
        else if(model.kings>0||animated)postInvalidateDelayed(66);
        else postInvalidateDelayed(700);
    }

    private void drawWorldBackground(
        Canvas c,
        int w,
        int h
    ){
        p.setColor(Color.WHITE);
        p.setFilterBitmap(true);
        c.drawBitmap(packs.landscape(),null,new RectF(-w*.12f,-h*.15f,w*1.12f,h*1.15f),p);
    }

    private void drawPillar(Canvas c,PointF q){
        float r=tileW*.15f;
        p.setColor(0xff865131);
        c.drawRoundRect(q.x-r,q.y-2*r,q.x+r,q.y+r*.35f,r*.18f,r*.18f,p);
        p.setColor(0xff197889);
        c.drawRect(q.x-r,q.y-1.6f*r,q.x+r,q.y-.9f*r,p);
        p.setColor(0xffffd383);
        c.drawOval(q.x-r,q.y-2.45f*r,q.x+r,q.y-1.65f*r,p);
    }

    private final boolean[][] occupiedWalls=new boolean[20][20];
    private void drawWallLinks(Canvas c){
        for(boolean[] row:occupiedWalls)java.util.Arrays.fill(row,false);
        for(GameModel.Building wall:model.buildings)if("wall".equals(wall.id))occupiedWalls[wall.x][wall.y]=true;
        p.setStrokeCap(Paint.Cap.ROUND);
        for(GameModel.Building wall:model.buildings){
            if(!"wall".equals(wall.id))continue;
            PointF a=tile(wall.x,wall.y);
            for(int axis=0;axis<2;axis++){
                int x=wall.x+axis,y=wall.y+1-axis;
                if(x>=20||y>=20||!occupiedWalls[x][y])continue;
                PointF b=tile(x,y);
                p.setStrokeWidth(tileH*.60f);
                p.setColor(0xff754627);
                c.drawLine(a.x,a.y,b.x,b.y,p);
                p.setColor(0xffb47c3e);
                c.drawLine(a.x,a.y-tileH*.32f,b.x,b.y-tileH*.32f,p);
                p.setStrokeWidth(tileH*.19f);p.setColor(0xffffd383);
                c.drawLine(a.x,a.y-tileH*.53f,b.x,b.y-tileH*.53f,p);
            }
        }
        p.setStrokeWidth(1);
    }

    private void drawGround(
        Canvas c
    ){
        for(int sum=0;sum<=38;sum++){
            for(int x=0;x<20;x++){
                int y=sum-x;

                if(y<0||y>=20)
                    continue;

                PointF q=tile(x,y);

                Path path=new Path();

                path.moveTo(
                    q.x,
                    q.y-tileH/2
                );

                path.lineTo(
                    q.x+tileW/2,
                    q.y
                );

                path.lineTo(
                    q.x,
                    q.y+tileH/2
                );

                path.lineTo(
                    q.x-tileW/2,
                    q.y
                );

                path.close();

                p.setStyle(Paint.Style.FILL);
                p.setColor(
                    (x+y)%2==0
                    ?0x356aa957
                    :0x4574b55f
                );

                c.drawPath(path,p);

                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1);
                p.setColor(0x454b793f);

                c.drawPath(path,p);

                p.setStyle(Paint.Style.FILL);
            }
        }
    }

    private void drawGrid(Canvas c){
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1);

        for(int i=0;i<=20;i++){
            PointF a=tile(i,0);
            PointF b=tile(i,20);

            p.setColor(0x28436f38);

            c.drawLine(
                a.x,a.y,
                b.x,b.y,
                p
            );

            PointF d=tile(0,i);
            PointF e=tile(20,i);

            c.drawLine(
                d.x,d.y,
                e.x,e.y,
                p
            );
        }

        p.setStyle(Paint.Style.FILL);
    }

    private PointF tile(
        int x,
        int y
    ){
        return new PointF(
            originX+
            (x-y)*tileW/2f,
            originY+
            (x+y)*tileH/2f
        );
    }

    private PointF untransform(
        float sx,
        float sy
    ){
        float cx=logicalWidth()*.5f;
        float cy=logicalHeight()*.46f;

        return new PointF(
            (sx-panX-cx)/zoom+cx,
            (sy-panY-cy)/zoom+cy
        );
    }

    private int[] screen(
        float sx,
        float sy
    ){
        PointF z=untransform(
            sx,
            sy
        );

        float x=
            (
                (z.y-originY)/(tileH/2f)+
                (z.x-originX)/(tileW/2f)
            )/2f;

        float y=
            (
                (z.y-originY)/(tileH/2f)-
                (z.x-originX)/(tileW/2f)
            )/2f;

        return new int[]{
            Math.round(x),
            Math.round(y)
        };
    }

    private Runnable raid;
    private long invasionStart;
    private int strikes,fired;
    void invade(Runnable after){
        raid=after;strikes=fired=0;invasionStart=android.os.SystemClock.uptimeMillis();invalidate();
    }
    private void drawRaid(Canvas c){
        float t=(android.os.SystemClock.uptimeMillis()-invasionStart)/1000f;
        PointF target=tile(9,9);
        PointF gun=tile(8,10);
        for(int i=0;i<5;i++){
            float local=t-i*.22f;
            if(local<0)continue;
            float dx=Math.max(0,1-local/2.5f)*tileW*7;
            float x=target.x-dx-tileW*(.55f+i%2*.42f);
            float y=target.y+(i-2)*tileH*.54f;
            if(i<2){
                float start=1.6f+i*.85f,phase=(t-start)/.55f;
                if(phase>=0&&phase<1){
                    if(fired<=i){fired=i+1;((MainActivity)getContext()).sounds.hit("cannon");}
                    p.setColor(0xff402015);
                    c.drawCircle(gun.x+(x-gun.x)*phase,gun.y-20+(y-gun.y)*phase-45*phase*(1-phase),4,p);
                }
                if(phase>=1){
                    if(phase<2)drawBitmapBottom(c,packs.spell(3,(int)((phase-1)*4)),x,y,tileW);
                    continue;
                }
            }
            int swing=dx==0&&Math.sin(local*10)>0?1:0;
            drawBitmapBottom(c,packs.invader(swing),x+swing*5,y+3*(float)Math.abs(Math.sin(local*9)),tileW*.83f);
        }
        if(t>2.6f){
            int n=Math.min(5,(int)((t-2.6f)*2)+1);
            if(n!=strikes){
                strikes=n;((MainActivity)getContext()).sounds.hit(n==5?"collapse":"impact");
            }
            float x=target.x,y=target.y-tileW;
            p.setColor(0xff261321);c.drawRect(x-25,y,x+25,y+5,p);
            p.setColor(0xffff6232);c.drawRect(x-25,y,x-25+50*(1-.16f*n),y+5,p);
            drawBitmapBottom(c,packs.spell(3,(int)(t*8)%4),x-6,target.y,tileW);
        }
        if(t>5.6f){
            Runnable done=raid;raid=null;
            model.gold=Math.max(0,model.gold-200);
            post(done);
        }
    }
    private void patrol(Canvas c){
        if(model.kings==0)return;
        for(GameModel.Building b:model.buildings)if(b.level>0&&"hall".equals(b.id)){
            PointF center=tile(b.x,b.y);
            for(int i=0;i<3;i++)if((model.kings&(1<<i))!=0){
                double a=android.os.SystemClock.uptimeMillis()*.0006+i*2.094;
                drawBitmapBottom(c,packs.champion(i,Math.sin(a)>0),
                    center.x+tileW*.83f*(float)Math.cos(a),center.y+tileH*.83f*(float)Math.sin(a),tileW*.71f);
            }
        }
    }
    private final float[] cloth=new float[9*5*2];
    private boolean animated;
    private void flag(Canvas c,Bitmap image,PointF q){
        animated=true;
        float time=android.os.SystemClock.uptimeMillis()*.005f;
        int n=0;
        for(int row=0;row<=4;row++)for(int col=0;col<=8;col++){
            float u=col/8f,v=row/4f;
            float free=Math.max(0,u-.22f)*(1-v*.7f);
            float wave=(float)Math.sin(time-u*7+v*.5f);
            cloth[n++]=q.x+tileW*(u-.48f+.055f*free*wave);
            cloth[n++]=q.y+tileW*(v-.85f+.11f*free*wave);
        }
        p.setColor(Color.WHITE);c.drawBitmapMesh(image,8,4,cloth,0,null,0,p);
    }
    private final ArrayList<GameModel.Building> sorted=new ArrayList<>();
    private int layoutHash;
    private void drawBuildings(Canvas c){
        animated=false;
        int hash=model.buildings.size();
        for(GameModel.Building v:model.buildings)hash=31*hash+System.identityHashCode(v)+v.x*20+v.y;
        if(hash!=layoutHash){
            sorted.clear();sorted.addAll(model.buildings);
            Collections.sort(sorted,(a,b)->Integer.compare(a.x+a.y,b.x+b.y));layoutHash=hash;
        }
        for(GameModel.Building b:sorted){
            PointF q=tile(b.x,b.y);
            if(c.quickReject(q.x-tileW,q.y-tileW*1.6f,q.x+tileW,q.y+tileH,Canvas.EdgeType.AA))continue;
            if(b.id.startsWith("flag")){flag(c,packs.building(b.id),q);continue;}
            if(b.level==0){
                drawBitmapBottom(c,packs.ui("builder"),q.x,q.y,tileW*.66f);
                text(c,model.remaining(b)+"s",q.x,q.y+5,7,Color.WHITE,Paint.Align.CENTER);
                continue;
            }
            boolean selected=
                b==selectedBuilding;

            if(selected){
                float pulse=
                    (float)(
                        .5+
                        .5*
                        Math.sin(
                            (System.currentTimeMillis()-
                            pulseStart)/180.0
                        )
                    );

                p.setColor(
                    Color.argb(
                        (int)(80+90*pulse),
                        255,
                        215,
                        80
                    )
                );

                c.drawCircle(
                    q.x,
                    q.y-20,
                    48+8*pulse,
                    p
                );
            }

            p.setColor(0x30000000);

            c.drawOval(
                new RectF(
                    q.x-tileW*.43f,
                    q.y-8,
                    q.x+tileW*.43f,
                    q.y+17
                ),
                p
            );

            if("wall".equals(b.id)){
                drawPillar(c,q);
                continue;
            }
            Bitmap bm=packs.building(b.id);

            if(bm!=null){
                drawBitmapBottom(
                    c,
                    bm,
                    q.x,
                    q.y+tileH*.49f,
                    tileW*(b.id.equals("wall")?.83f:1.04f)
                );
            }else{
                p.setColor(0xff8e6449);

                c.drawRoundRect(
                    new RectF(
                        q.x-28,
                        q.y-56,
                        q.x+tileW*.35f,
                        q.y
                    ),
                    10,
                    10,
                    p
                );
            }

            if(selected)drawLevelBadge(
                c,
                q.x+tileW*.35f,
                q.y-tileW*.78f,
                b.level
            );

            if(selected)
                drawBuildingRing(c,q);
        }
    }

    private void drawBuildingRing(
        Canvas c,
        PointF q
    ){
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3);
        p.setColor(0xffffd65a);

        c.drawOval(
            new RectF(
                q.x-42,
                q.y-17,
                q.x+42,
                q.y+17
            ),
            p
        );

        p.setStyle(Paint.Style.FILL);
    }

    private void drawLevelBadge(
        Canvas c,
        float x,
        float y,
        int level
    ){
        p.setColor(0xee1d2930);

        c.drawRoundRect(
            new RectF(
                x-22,
                y-14,
                x+22,
                y+14
            ),
            12,
            12,
            p
        );

        text(
            c,
            "L"+level,
            x,
            y+5,
            10,
            Color.WHITE,
            Paint.Align.CENTER
        );
    }

    private void drawTopHud(
        Canvas c,
        int w,
        int h
    ){
        float left=16;
        float top=15;

        profileRect.set(
            left,
            top,
            Math.min(370,w*.31f),
            top+78
        );

        shadow.setColor(0xff17242a);
        c.drawRoundRect(
            profileRect,
            21,
            21,
            shadow
        );

        shadow.clearShadowLayer();

        p.setColor(0xff263841);

        c.drawRoundRect(
            profileRect,
            21,
            21,
            p
        );

        p.setColor(0xffb8742f);

        c.drawCircle(
            left+39,
            top+39,
            27,
            p
        );

        text(
            c,
            String.valueOf(model.level),
            left+39,
            top+46,
            17,
            Color.WHITE,
            Paint.Align.CENTER
        );

        text(
            c,
            playerName.length()>18?playerName.substring(0,17)+"…":playerName,
            left+78,
            top+31,
            15,
            Color.WHITE,
            Paint.Align.LEFT
        );

        text(
            c,
            "#"+
            (model.playerId>0?
            model.playerId:
            "OFF"),
            left+78,
            top+52,
            10,
            0xffb6c6cb,
            Paint.Align.LEFT
        );

        p.setColor(0xff101a1f);

        c.drawRoundRect(
            left+78,
            top+59,
            profileRect.right-12,
            top+68,
            5,
            5,
            p
        );

        p.setColor(0xffe2a438);

        float xp=Math.max(
            0,
            Math.min(
                1,
                model.xp/Math.max(
                    1f,
                    model.level*220f
                )
            )
        );

        c.drawRoundRect(
            left+78,
            top+59,
            left+78+
            (profileRect.right-left-90)*xp,
            top+68,
            5,
            5,
            p
        );
    }

    private final int[] hudColors={0xffffc23d,0xffd36eff,0xff43edbb};
    private final String[] coins={"gold","elixir","gem"};
    private void drawResources(Canvas c,int w){
        float width=184,x=w-width-16;
        for(int i=0;i<3;i++){
            float y=12+i*49;
            int amount=i==0?model.gold:i==1?model.elixir:model.gems;
            p.setColor(0xed102737);c.drawRoundRect(x,y,x+width,y+44,14,14,p);
            p.setColor(Color.WHITE);c.drawBitmap(packs.ui(coins[i]),null,new RectF(x+4,y+2,x+44,y+42),p);
            float left=x+51,right=x+width-12,top=y+32;
            p.setColor(0xff050d14);c.drawRoundRect(left,top,right,top+5,3,3,p);
            float fraction=Math.min(1,amount/(i==2?500f:10000f*model.townHallLevel));
            p.setShader(new LinearGradient(left,top,right,top,hudColors[i],Color.WHITE,Shader.TileMode.CLAMP));
            c.drawRoundRect(left,top,left+(right-left)*fraction,top+5,3,3,p);p.setShader(null);
            text(c,formatNumber(amount),(left+right)*.5f,y+24,18,Color.WHITE,Paint.Align.CENTER);
        }
    }

    private String formatNumber(int n){
        if(n>=1000000)
            return String.format(
                Locale.US,
                "%.1fM",
                n/1000000f
            );

        if(n>=1000)
            return String.format(
                Locale.US,
                "%.1fK",
                n/1000f
            );

        return String.valueOf(n);
    }

    private void drawBuilderPanel(
        Canvas c,
        int w,
        int h
    ){
        builderRect.set(
            18,
            h*.28f,
            100,
            h*.28f+72
        );

        p.setColor(0xf2114652);

        c.drawRoundRect(
            builderRect,
            19,
            19,
            p
        );

        Bitmap b=packs.ui("builder");

        if(b!=null){
            p.setColor(Color.WHITE);
        c.drawBitmap(
                b,
                null,
                new RectF(
                    builderRect.left+15,
                    builderRect.top+10,
                    builderRect.left+58,
                    builderRect.top+53
                ),
                p
            );
        }

        text(
            c,
            "سازنده",
            builderRect.centerX(),
            builderRect.bottom-12,
            10,
            Color.WHITE,
            Paint.Align.CENTER
        );

        p.setColor(0xffd48b2e);

        c.drawCircle(
            builderRect.right-9,
            builderRect.top+10,
            9,
            p
        );

        text(
            c,
            String.valueOf(Math.max(0,model.builders-model.jobs.size())),
            builderRect.right-9,
            builderRect.top+14,
            8,
            Color.WHITE,
            Paint.Align.CENTER
        );
    }

    private void drawSideButtons(
        Canvas c,
        int w,
        int h
    ){
        chatButton.set(
            14,
            h*.43f,
            86,
            h*.43f+70
        );

        p.setColor(0xf2114652);

        c.drawRoundRect(
            chatButton,
            19,
            19,
            p
        );

        Bitmap chat=packs.ui("chat");

        if(chat!=null){
            p.setColor(Color.WHITE);
        c.drawBitmap(
                chat,
                null,
                new RectF(
                    chatButton.left+15,
                    chatButton.top+9,
                    chatButton.left+57,
                    chatButton.top+51
                ),
                p
            );
        }

        text(
            c,
            "چت",
            chatButton.centerX(),
            chatButton.bottom-10,
            10,
            Color.WHITE,
            Paint.Align.CENTER
        );

        p.setColor(0xffdb3f45);

        c.drawCircle(
            chatButton.right-7,
            chatButton.top+7,
            8,
            p
        );

        text(
            c,
            "!",
            chatButton.right-7,
            chatButton.top+11,
            9,
            Color.WHITE,
            Paint.Align.CENTER
        );
    }

    private static final String[] NAV_KEYS={"attack","shop","army","clan","profile"};
    private static final String[] NAV_NAMES={"نبرد","بازار","سپاه","خاندان","فرمانده"};
    private void drawBottomBar(Canvas c,int w,int h){
        float size=Math.min(82,h*.135f);
        for(int i=0;i<5;i++){
            float x=i==0?16:w-16-size-(i-1)*(size+8);
            RectF r=nav[i];if(r==null)nav[i]=r=new RectF();
            r.set(x,h-size-14,x+size,h-14);
            p.setColor(i==0?0xff963821:0xed0d3741);
            c.drawRoundRect(r,18,18,p);
            p.setColor(Color.WHITE);
            c.drawBitmap(packs.ui(NAV_KEYS[i]),null,new RectF(x+size*.2f,r.top+3,x+size*.8f,r.top+size*.64f),p);
            text(c,NAV_NAMES[i],r.centerX(),r.bottom-9,14,0xffffedc4,Paint.Align.CENTER);
        }
    }
    private void drawBuildHint(
        Canvas c,
        int w,
        String value
    ){
        p.setColor(0xf025363e);

        RectF r=new RectF(
            w/2f-270,
            92,
            w/2f+270,
            145
        );

        c.drawRoundRect(
            r,
            18,
            18,
            p
        );

        text(
            c,
            value,
            w/2f,
            125,
            13,
            Color.WHITE,
            Paint.Align.CENTER
        );
    }

    private void drawBuildingPanel(
        Canvas c,
        int w,
        int h
    ){
        if(selectedBuilding==null)
            return;

        float left=
            w*.5f-185;

        float right=
            w*.5f+185;

        selectedRect.set(
            left,
            h*.66f,
            right,
            h*.66f+82
        );

        p.setColor(0xf01d2d34);

        c.drawRoundRect(
            selectedRect,
            22,
            22,
            p
        );

        String name;

        try{
            name=
                GameCatalog
                .building(
                    selectedBuilding.id
                ).name;
        }catch(Exception e){
            name=selectedBuilding.id;
        }

        text(
            c,
            name+
            "   •   سطح "+
            selectedBuilding.level,
            left+18,
            selectedRect.top+27,
            13,
            Color.WHITE,
            Paint.Align.LEFT
        );

        int cost=
            NativeBridge.upgradeCost(
                selectedBuilding.id,
                selectedBuilding.level
            );

        if(model.jobs.containsKey(selectedBuilding.instance)){
            text(c,"کارگاه • "+model.remaining(selectedBuilding)+"s",left+18,selectedRect.top+59,15,0xffffd993,Paint.Align.LEFT);
        }else if("hall".equals(selectedBuilding.id)){
            text(c,"تالار شاهان ◀",left+18,selectedRect.top+59,15,0xffffda72,Paint.Align.LEFT);
        }else if("barracks".equals(selectedBuilding.id)){
            text(c,"ورود به سربازخانه ◀",left+18,selectedRect.top+59,15,0xffffda72,Paint.Align.LEFT);
        }else if(cost<0){
            text(
                c,
                "حداکثر سطح",
                left+18,
                selectedRect.top+54,
                11,
                0xffd5a44d,
                Paint.Align.LEFT
            );
        }else{
            text(
                c,
                "ارتقا   "+cost+" طلا",
                left+18,
                selectedRect.top+54,
                11,
                0xffffc65b,
                Paint.Align.LEFT
            );
        }

        p.setColor(0xffc8752b);

        c.drawRoundRect(
            new RectF(
                right-125,
                selectedRect.top+15,
                right-18,
                selectedRect.top+65
            ),
            15,
            15,
            p
        );

        text(
            c,
            model.jobs.containsKey(selectedBuilding.instance)?"زمان":cost<0?"بستن":"ارتقا",
            right-71,
            selectedRect.top+47,
            12,
            Color.WHITE,
            Paint.Align.CENTER
        );
    }

    private void drawToast(
        Canvas c,
        int w,
        int h
    ){
        p.setColor(0xee101b21);

        RectF r=new RectF(
            w/2f-250,
            h*.80f-50,
            w/2f+250,
            h*.80f-8
        );

        c.drawRoundRect(
            r,
            15,
            15,
            p
        );

        text(
            c,
            toast,
            w/2f,
            r.centerY()+5,
            12,
            Color.WHITE,
            Paint.Align.CENTER
        );
    }

    @Override
    public boolean onTouchEvent(MotionEvent e){if(raid!=null)return true;
        scaleDetector.onTouchEvent(e);
        gestureDetector.onTouchEvent(e);
        return true;
    }

    private boolean handleTap(
        float x,
        float y
    ){
        if(
            chatButton.contains(x,y)
        ){
            listener.chat();
            return true;
        }

        if(builderRect.contains(x,y)){listener.builders();return true;}
        if(profileRect.contains(x,y)){listener.profile();return true;}
        for(int i=0;i<nav.length;i++){
            if(
                nav[i]!=null&&
                nav[i].contains(x,y)
            ){
                switch(i){
                    case 0:
                        listener.attack();
                        break;

                    case 1:
                        listener.shop();
                        break;

                    case 2:
                        listener.army();
                        break;

                    case 3:
                        listener.clan();
                        break;

                    case 4:
                        listener.profile();
                        break;
                }

                return true;
            }
        }

        if(
            selectedBuilding!=null&&
            selectedRect.contains(x,y)
        ){
            if(model.jobs.containsKey(selectedBuilding.instance)){selectedBuilding=null;listener.builders();return true;}
            if("hall".equals(selectedBuilding.id)&&x<=selectedRect.right-145){
                selectedBuilding=null;listener.hall();return true;
            }
            if("barracks".equals(selectedBuilding.id)&&x<=selectedRect.right-145){
                selectedBuilding=null;listener.army();return true;
            }
            int cost=
                selectedBuilding.level==0?-1:NativeBridge.upgradeCost(
                    selectedBuilding.id,
                    selectedBuilding.level
                );

            if(
                cost>=0&&
                x>selectedRect.right-145
            ){
                listener.upgrade(
                    selectedBuilding
                );
            }else{
                selectedBuilding=null;
                invalidate();
            }

            return true;
        }

        if(y<90||y>logicalHeight()*.80f)
            return false;

        int[] t=screen(x,y);

        if(
            t[0]<0||
            t[0]>=20||
            t[1]<0||
            t[1]>=20
        )
            return true;

        GameModel.Building hit=
            model.at(t[0],t[1]);

        if(buildMode!=null){
            if(hit!=null){
                if("wall".equals(buildMode.id)){buildMode=null;showBuildHint=false;invalidate();return true;}
                showToast(
                    "این خانه اشغال است"
                );
                return true;
            }

            listener.placeBuilding(
                buildMode,
                t[0],
                t[1]
            );

            if(!"wall".equals(buildMode.id)||model.gold<buildMode.cost){
                buildMode=null;
                showBuildHint=false;
            }else showToast("برای پایان دیوارکشی روی یک ساختمان بزن");

            invalidate();
            return true;
        }

        if(hit==null&&selectedBuilding==null){
            for(GameModel.Building b:model.buildings){
                PointF q=tile(b.x,b.y),touch=untransform(x,y);
                if(Math.abs(q.x-touch.x)<tileW*.36f&&q.y-touch.y>=0&&q.y-touch.y<tileW*.64f)hit=b;
            }
        }
        if(selectedBuilding!=null && hit==null){
            GameModel.Building moving=selectedBuilding;
            selectedBuilding=null;
            listener.moveBuilding(moving,t[0],t[1]);
            invalidate();
            return true;
        }
        selectedBuilding=hit;

        if(hit!=null){
            int cost=
                NativeBridge.upgradeCost(
                    hit.id,
                    hit.level
                );

            if(hit.id.equals("barracks")){
                toastUntil=0;
            }else if(cost>=0){
                showToast(
                    "جابجایی با لمس خانه خالی • ارتقا از پنل"
                );
            }else{
                showToast(
                    "برای جابجایی خانه خالی را لمس کن"
                );
            }
        }

        invalidate();

        return true;
    }

    private void drawBitmapBottom(
        Canvas c,
        Bitmap b,
        float cx,
        float bottom,
        float max
    ){
        float scale=Math.min(
            max/
            Math.max(1,b.getWidth()),
            max/
            Math.max(1,b.getHeight())
        );

        float ww=b.getWidth()*scale;
        float hh=b.getHeight()*scale;

        p.setColor(Color.WHITE);
        c.drawBitmap(
            b,
            null,
            new RectF(
                cx-ww/2,
                bottom-hh,
                cx+ww/2,
                bottom
            ),
            p
        );
    }

    private void text(
        Canvas c,
        String s,
        float x,
        float y,
        float size,
        int color,
        Paint.Align a
    ){
        p.setShader(null);
        p.setColor(color);
        p.setTextSize(size);
        p.setTextAlign(a);
        p.setTypeface(dry);
        c.drawText(
            s==null?"":s,
            x,
            y,
            p
        );
    }

    private float densityScale(){return Math.max(.01f,Math.min(getWidth()/1080f,getHeight()/610f));}
    private int logicalWidth(){return Math.round(getWidth()/densityScale());}
    private int logicalHeight(){return Math.round(getHeight()/densityScale());}
}
