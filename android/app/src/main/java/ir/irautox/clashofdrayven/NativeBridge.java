package ir.irautox.clashofdrayven;
final class NativeBridge {
 static String host="irautox.ir:8456";
 static String serverBase(){return "http://"+host;}
 static String version(){return "7.4.0";}
 static String catalogJson(){return "{\"buildings\": [{\"id\": \"goldmine\", \"name\": \"معدن طلا\", \"currency\": \"gold\", \"cost\": 800, \"max\": 12, \"power\": 12, \"art\": [\"gold\", \"mine\"]}, {\"id\": \"elixircollector\", \"name\": \"پمپ اکسیر\", \"currency\": \"gold\", \"cost\": 850, \"max\": 12, \"power\": 12, \"art\": [\"elixir\", \"collector\"]}, {\"id\": \"goldstorage\", \"name\": \"مخزن طلا\", \"currency\": \"gold\", \"cost\": 1200, \"max\": 12, \"power\": 12, \"art\": [\"gold\", \"storage\"]}, {\"id\": \"elixirstorage\", \"name\": \"مخزن اکسیر\", \"currency\": \"gold\", \"cost\": 1250, \"max\": 12, \"power\": 12, \"art\": [\"elixir\", \"storage\"]}, {\"id\": \"barracks\", \"name\": \"سربازخانه\", \"currency\": \"elixir\", \"cost\": 1200, \"max\": 12, \"power\": 12, \"art\": [\"barrack\", \"\"]}, {\"id\": \"armycamp\", \"name\": \"کمپ ارتش\", \"currency\": \"elixir\", \"cost\": 1500, \"max\": 10, \"power\": 10, \"art\": [\"army\", \"camp\"]}, {\"id\": \"cannon\", \"name\": \"توپ\", \"currency\": \"gold\", \"cost\": 1100, \"max\": 12, \"power\": 12, \"art\": [\"cannon\", \"\"]}, {\"id\": \"archertower\", \"name\": \"برج کماندار\", \"currency\": \"gold\", \"cost\": 1600, \"max\": 12, \"power\": 12, \"art\": [\"archer\", \"tower\"]}, {\"id\": \"mortar\", \"name\": \"خمپاره‌انداز\", \"currency\": \"gold\", \"cost\": 2400, \"max\": 10, \"power\": 10, \"art\": [\"mortar\", \"\"]}, {\"id\": \"airdefense\", \"name\": \"دفاع هوایی\", \"currency\": \"gold\", \"cost\": 3100, \"max\": 10, \"power\": 10, \"art\": [\"air\", \"defense\"]}, {\"id\": \"wall\", \"name\": \"دیوار\", \"currency\": \"gold\", \"cost\": 180, \"max\": 15, \"power\": 15, \"art\": [\"wall\", \"\"]}, {\"id\": \"clancastle\", \"name\": \"قلعه کلن\", \"currency\": \"gold\", \"cost\": 5000, \"max\": 8, \"power\": 8, \"art\": [\"clan\", \"castle\"]}], \"units\": [{\"id\": \"vanguard\", \"name\": \"پیشتاز\", \"currency\": \"elixir\", \"cost\": 250, \"max\": 12, \"power\": 12, \"art\": [\"soldier\", \"front\"]}, {\"id\": \"ranger\", \"name\": \"تیرانداز\", \"currency\": \"elixir\", \"cost\": 350, \"max\": 15, \"power\": 15, \"art\": [\"officer\", \"front\"]}, {\"id\": \"rogue\", \"name\": \"یاغی\", \"currency\": \"elixir\", \"cost\": 450, \"max\": 17, \"power\": 17, \"art\": [\"soldier\", \"left\"]}, {\"id\": \"breaker\", \"name\": \"دیوارشکن\", \"currency\": \"elixir\", \"cost\": 600, \"max\": 24, \"power\": 24, \"art\": [\"soldier\", \"right\"]}, {\"id\": \"brute\", \"name\": \"غول\", \"currency\": \"elixir\", \"cost\": 850, \"max\": 30, \"power\": 30, \"art\": [\"officer\", \"back\"]}, {\"id\": \"mage\", \"name\": \"جادوگر\", \"currency\": \"elixir\", \"cost\": 1100, \"max\": 38, \"power\": 38, \"art\": [\"officer\", \"left\"]}, {\"id\": \"healer\", \"name\": \"شفادهنده\", \"currency\": \"elixir\", \"cost\": 1350, \"max\": 44, \"power\": 44, \"art\": [\"officer\", \"right\"]}, {\"id\": \"stormcaller\", \"name\": \"طوفان‌خوان\", \"currency\": \"elixir\", \"cost\": 4200, \"max\": 70, \"power\": 70, \"art\": [\"officer\", \"front\"]}, {\"id\": \"guardian\", \"name\": \"شاهین زرین\", \"currency\": \"gems\", \"cost\": 150, \"power\": 105, \"art\": [\"guardian\"]}, {\"id\": \"mist\", \"name\": \"بانوی مه\", \"currency\": \"gems\", \"cost\": 150, \"power\": 105, \"art\": [\"mist\"]}]}";}
 static float[] unitCombat(String id){switch(id){
 case "vanguard":return new float[]{.135f,.052f,20.0f,.70f};
case "ranger":return new float[]{.132f,.120f,25.5f,.70f};
case "rogue":return new float[]{.225f,.052f,29.0f,.43f};
case "breaker":return new float[]{.138f,.054f,42.0f,.76f};
case "brute":return new float[]{.092f,.056f,51.0f,1.10f};
case "mage":return new float[]{.130f,.122f,65.0f,.72f};
case "healer":return new float[]{.128f,.118f,23.0f,.66f};
case "stormcaller":return new float[]{.162f,.132f,118.0f,.78f};

 case "guardian":return new float[]{.21f,.14f,150,.71f};
 default:return new float[]{.16f,.19f,124,.65f};}}
 static float[] buildingCombat(String id,int l){
 float r,d,t;
 switch(id){
 case "cannon":r=.20f;d=17;t=.95f;break;
 case "archertower":r=.25f;d=14;t=.72f;break;
 case "mortar":r=.31f;d=30;t=1.8f;break;
 case "airdefense":r=.28f;d=24;t=1.2f;break;
 case "clancastle":r=.24f;d=19;t=.92f;break;
 default:return new float[3];}
 return new float[]{r,d*(1+(l-1)*.11f),Math.max(.35f,t-(l-1)*.015f)};}
 static float enemyHp(String id,int l){switch(id){
 case "townhall":return 950+l*45;
 case "mortar":case "clancastle":return 620+l*30;
 case "cannon":case "archertower":case "airdefense":return 470+l*24;
 default:return 350+l*18;}}
 static int[] spend(String c,int g,int e,int m,int a){
 int[] v={0,g,e,m};int i=c.equals("gold")?1:c.equals("elixir")?2:3;
 if(a>=0&&v[i]>=a){v[i]-=a;v[0]=1;}return v;}
 static int[] production(String[] ids,int[] levels){
 int[] v={0,0};for(int i=0;i<ids.length;i++){
 if(ids[i].equals("goldmine"))v[0]+=2+levels[i]*2;
 if(ids[i].equals("elixircollector"))v[1]+=2+levels[i]*2;}return v;}
 static int[] gainXp(int x,int l,int g,int a){x+=a;while(x>=l*220){x-=l++*220;g+=10;}return new int[]{x,l,g};}
 static int upgradeCost(String id,int l){GameCatalog.BuildingSpec b=GameCatalog.building(id);
 return b==null||l>=b.max?-1:(int)((id.equals("townhall")?6500:b.cost)*Math.pow(1.72,l-1));}
 static int battleStars(int d,boolean t){return (d>=50?1:0)+(t?1:0)+(d>=100?1:0);}
 static int[] lootPreview(int l){return new int[]{1200+l*130,1000+l*110};}
 static int[] battleReward(int l,int d,int s){int[] v=lootPreview(l);return new int[]{v[0]*d/100+s*180,v[1]*d/100+s*150};}
 static String rankName(int p){return p>=6200?"اسطوره درایون":p>=5000?"تایتان":p>=4100?"قهرمان":p>=3200?"استاد":p>=2500?"کریستال":p>=1800?"طلا":p>=1200?"نقره":"برنز";}
 static String loadingTip(int seed){return (seed&1)==0?"برای آموزش نیرو سربازخانه بساز":"شاهین زرین را از فروشگاه به خدمت بگیر";}
}
