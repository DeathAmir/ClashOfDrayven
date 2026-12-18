package ir.irautox.clashofdrayven;
final class NativeBridge {
 static { System.loadLibrary("IrAutoX"); }
 static native boolean configure(byte[] zlib,boolean commit);
 static native void simulate(float[] units,int n,float[] targets,int m,float dt,int kings);
 static native String serverBase();
 static native String fingerprint();
 static int rule(int op,String id,int a){return (int)callLua(op,id,a,0,0,0)[0];}
 static double[] stage(int n,int index){return callLua(21,"",n,index,0,0);}
 static double[] skill(String id,int level){return callLua(26,id,level,0,0,0);}

 static synchronized native boolean scripts(byte[] source,boolean commit);
 static int limit(String id,int level){return (int)callLua(12,id,level,0,0,0)[0];}
 static int batch(int level){return Math.min(20,(int)callLua(15,"",level,0,0,0)[0]);}
 static int unlock(String id){return (int)callLua(13,id,0,0,0,0)[0];}
 static String version(){return "12.0.0";}
 static String catalogJson(){return "{\"buildings\": [{\"id\": \"goldmine\", \"name\": \"معدن طلا\", \"currency\": \"gold\", \"cost\": 800, \"max\": 12, \"power\": 12, \"art\": [\"gold\", \"mine\"]}, {\"id\": \"elixircollector\", \"name\": \"پمپ اکسیر\", \"currency\": \"gold\", \"cost\": 850, \"max\": 12, \"power\": 12, \"art\": [\"elixir\", \"collector\"]}, {\"id\": \"goldstorage\", \"name\": \"مخزن طلا\", \"currency\": \"gold\", \"cost\": 1200, \"max\": 12, \"power\": 12, \"art\": [\"gold\", \"storage\"]}, {\"id\": \"elixirstorage\", \"name\": \"مخزن اکسیر\", \"currency\": \"gold\", \"cost\": 1250, \"max\": 12, \"power\": 12, \"art\": [\"elixir\", \"storage\"]}, {\"id\": \"barracks\", \"name\": \"سربازخانه\", \"currency\": \"elixir\", \"cost\": 1200, \"max\": 12, \"power\": 12, \"art\": [\"barrack\", \"\"]}, {\"id\": \"armycamp\", \"name\": \"کمپ ارتش\", \"currency\": \"elixir\", \"cost\": 1500, \"max\": 10, \"power\": 10, \"art\": [\"army\", \"camp\"]}, {\"id\": \"cannon\", \"name\": \"توپ\", \"currency\": \"gold\", \"cost\": 1100, \"max\": 12, \"power\": 12, \"art\": [\"cannon\", \"\"]}, {\"id\": \"archertower\", \"name\": \"برج کماندار\", \"currency\": \"gold\", \"cost\": 1600, \"max\": 12, \"power\": 12, \"art\": [\"archer\", \"tower\"]}, {\"id\": \"mortar\", \"name\": \"خمپاره‌انداز\", \"currency\": \"gold\", \"cost\": 2400, \"max\": 10, \"power\": 10, \"art\": [\"mortar\", \"\"]}, {\"id\": \"airdefense\", \"name\": \"دفاع هوایی\", \"currency\": \"gold\", \"cost\": 3100, \"max\": 10, \"power\": 10, \"art\": [\"air\", \"defense\"]}, {\"id\": \"wall\", \"name\": \"دیوار\", \"currency\": \"gold\", \"cost\": 180, \"max\": 15, \"power\": 15, \"art\": [\"wall\", \"\"]}, {\"id\": \"clancastle\", \"name\": \"قلعه کلن\", \"currency\": \"gold\", \"cost\": 5000, \"max\": 8, \"power\": 8, \"art\": [\"clan\", \"castle\"]}, {\"id\": \"hall\", \"name\": \"تالار قهرمانان\", \"cost\": 1800, \"max\": 10, \"power\": 20, \"currency\": \"gold\", \"art\": [\"hall\"]}, {\"id\": \"flag0\", \"name\": \"پرچم ایران\", \"cost\": 100, \"currency\": \"gold\", \"max\": 1, \"power\": 0, \"art\": [\"flags\"]}, {\"id\": \"flag1\", \"name\": \"پرچم درفش کاویان\", \"cost\": 100, \"currency\": \"gold\", \"max\": 1, \"power\": 0, \"art\": [\"flags\"]}, {\"id\": \"flag2\", \"name\": \"پرچم سیمرغ\", \"cost\": 100, \"currency\": \"gold\", \"max\": 1, \"power\": 0, \"art\": [\"flags\"]}, {\"id\": \"flag3\", \"name\": \"پرچم شیر زرین\", \"cost\": 100, \"currency\": \"gold\", \"max\": 1, \"power\": 0, \"art\": [\"flags\"]}], \"units\": [{\"id\": \"vanguard\", \"name\": \"پیشتاز\", \"currency\": \"elixir\", \"cost\": 250, \"max\": 12, \"power\": 12, \"art\": [\"soldier\", \"front\"]}, {\"id\": \"ranger\", \"name\": \"تیرانداز\", \"currency\": \"elixir\", \"cost\": 350, \"max\": 15, \"power\": 15, \"art\": [\"officer\", \"front\"]}, {\"id\": \"rogue\", \"name\": \"یاغی\", \"currency\": \"elixir\", \"cost\": 450, \"max\": 17, \"power\": 17, \"art\": [\"soldier\", \"left\"]}, {\"id\": \"breaker\", \"name\": \"دیوارشکن\", \"currency\": \"elixir\", \"cost\": 600, \"max\": 24, \"power\": 24, \"art\": [\"soldier\", \"right\"]}, {\"id\": \"brute\", \"name\": \"غول\", \"currency\": \"elixir\", \"cost\": 850, \"max\": 30, \"power\": 30, \"art\": [\"officer\", \"back\"]}, {\"id\": \"mage\", \"name\": \"جادوگر\", \"currency\": \"elixir\", \"cost\": 1100, \"max\": 38, \"power\": 38, \"art\": [\"officer\", \"left\"]}, {\"id\": \"healer\", \"name\": \"شفادهنده\", \"currency\": \"elixir\", \"cost\": 1350, \"max\": 44, \"power\": 44, \"art\": [\"officer\", \"right\"]}, {\"id\": \"stormcaller\", \"name\": \"طوفان‌خوان\", \"currency\": \"elixir\", \"cost\": 4200, \"max\": 70, \"power\": 70, \"art\": [\"officer\", \"front\"]}, {\"id\": \"guardian\", \"name\": \"شاهین زرین\", \"currency\": \"gems\", \"cost\": 150, \"power\": 105, \"art\": [\"guardian\"]}, {\"id\": \"mist\", \"name\": \"بانوی مه\", \"currency\": \"gems\", \"cost\": 150, \"power\": 105, \"art\": [\"mist\"]}, {\"id\": \"cyrus\", \"name\": \"کوروش\", \"cost\": 0, \"currency\": \"gems\", \"power\": 120, \"art\": [\"hero\"]}, {\"id\": \"shapur\", \"name\": \"شاپور\", \"cost\": 0, \"currency\": \"gems\", \"power\": 120, \"art\": [\"hero\"]}, {\"id\": \"nader\", \"name\": \"نادرشاه\", \"cost\": 0, \"currency\": \"gems\", \"power\": 120, \"art\": [\"hero\"]}]}";}
 static double[] strike(String id){return callLua(9,id,0,0,0,0);}
 private static synchronized native double[] callLua(int op,String id,int a,int b,int c,int d);
 static float[] unitCombat(String id){
     double[] r=callLua(1,id,0,0,0,0);
     return new float[]{(float)r[0],(float)r[1],(float)r[2],(float)r[3]};
 }
 static float[] buildingCombat(String id,int level){
     double[] r=callLua(2,id,level,0,0,0);
     return new float[]{(float)r[0],(float)r[1],(float)r[2]};
 }
 static float enemyHp(String id,int l){return (float)callLua(3,id,l,0,0,0)[0];}
 static int[] spend(String c,int g,int e,int m,int a){
     double[] r=callLua(4,c,g,e,m,a);
     return new int[]{(int)r[0],(int)r[1],(int)r[2],(int)r[3]};
 }
 static int[] production(String[] ids,int[] levels){
 int[] v={0,0};for(int i=0;i<ids.length;i++){
 if(levels[i]<1)continue;
 if(ids[i].equals("goldmine"))v[0]+=rule(28,"",levels[i]);
 if(ids[i].equals("elixircollector"))v[1]+=rule(28,"",levels[i]);}return v;}
 static int[] gainXp(int x,int l,int g,int a){
     double[] r=callLua(5,"",x,l,g,a);
     return new int[]{(int)r[0],(int)r[1],(int)r[2]};
 }
 static int upgradeCost(String id,int l){
     GameCatalog.BuildingSpec b=GameCatalog.building(id);
     return b==null?-1:(int)callLua(6,id,l,b.max,id.equals("townhall")?6500:b.cost,0)[0];
 }
 static int battleStars(int d,boolean t){return (int)callLua(7,"",d,t?1:0,0,0)[0];}
 static int[] lootPreview(int l){return battleReward(l,100,0);}
 static int[] battleReward(int l,int d,int s){
     double[] r=callLua(8,"",l,d,s,0);return new int[]{(int)r[0],(int)r[1]};
 }
 static String rankName(int p){return p>=6200?"اسطوره پارس":p>=5000?"تایتان":p>=4100?"قهرمان":p>=3200?"استاد":p>=2500?"کریستال":p>=1800?"طلا":p>=1200?"نقره":"برنز";}
 static String loadingTip(int seed){return (seed&1)==0?"برای آموزش نیرو سربازخانه بساز":"شاهین زرین را از فروشگاه به خدمت بگیر";}
}
