package ir.irautox.clashofdrayven;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.util.Log;
import org.json.*;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

final class PackManager {
    private static InputStream atlas(Context c,String key)throws IOException{
        try(DataInputStream in=new DataInputStream(c.getAssets().open("world.atlas",android.content.res.AssetManager.ACCESS_RANDOM))){
            if(in.readInt()!=0x49525831)throw new IOException("Atlas format");
            int count=in.readInt(),offset=0;
            if(count<1||count>128)throw new IOException("Atlas index");
            for(int i=0;i<count;i++){
                byte[] name=new byte[20];in.readFully(name);
                int size=in.readInt();
                if(size<=0||size>8400000)throw new IOException("Atlas size");
                if(key.equals(new String(name,"US-ASCII").trim())){
                    int skip=offset+24*(count-1-i);
                    if(in.skipBytes(skip)!=skip)throw new EOFException();
                    byte[] data=new byte[size];in.readFully(data);
                    return new ByteArrayInputStream(data);
                }
                offset+=size;
            }
            throw new IOException("Missing atlas entry");
        }
    }
    interface Progress { void update(int percent,String stage); }
    private static final String[] NAMES={"loading","title","panels","icons","city","valley","army","heroes","mages","kings","fx","barracks","hud","town","military","defenses","loot","magic","market","guide","invaders","frames","gameplay","rules"};
    private static final List<String> ICONS=Arrays.asList("attack","shop","army","clan","profile","builder","chat","star","gold","elixir","gem","settings","eagle","scroll","fire","shield");
    private static final List<String> CITY=Arrays.asList("townhall","goldmine","elixircollector","goldstorage","elixirstorage","barracks","armycamp","cannon","archertower","mortar","airdefense","wall","clancastle","pine","rocks","fountain");
    private static final List<String> TROOPS=Arrays.asList("vanguard","ranger","rogue","breaker","brute","mage","guardian","mist","healer","stormcaller");
    private final Map<String,Bitmap> images=new HashMap<>();
    private final Map<String,String> active=new HashMap<>();
    private final Context app;
    private final File cache;
    private final SharedPreferences index;
    private final Typeface typeface;
    private final String base=NativeBridge.serverBase()+"#12#"+NativeBridge.fingerprint();

    private PackManager(Context context){
        app=context.getApplicationContext();
        typeface=Typeface.createFromAsset(app.getAssets(),"fonts/vazir.ttf");
        cache=new File(app.getFilesDir(),"dawn-v2");
        index=app.getSharedPreferences("dawn-v2",0);
        if(base.equals(index.getString("host",""))){
            for(String name:index.getAll().keySet()){
                String hash=index.getString(name,"");
                if(hash.matches("[0-9a-f]{64}"))active.put(name,hash);
            }
        }
    }

    static PackManager prepare(Context c,Progress progress){
        PackManager pm=new PackManager(c);
        try{
            pm.refresh(progress);
        }catch(Exception e){
            Log.w("Dawn","Keeping installed artwork",e);
            progress.update(85,"ادامه با آخرین بسته سالم");
        }
        try{
            String id=pm.active.get("rules");
            if(id==null||!pm.file(id).isFile()||!pm.loadRules(pm.file(id),true)){
                try(InputStream input=atlas(pm.app,"rules")){
                    NativeBridge.configure(readBytes(input,4096),true);
                }
            }
        }catch(Exception e){Log.w("Dawn","Default rules",e);}
        String script=pm.active.get("gameplay");
        if(script!=null)try(InputStream in=new InflaterInputStream(new FileInputStream(pm.file(script)))){
            NativeBridge.scripts(readBytes(in,65536),true);
        }catch(IOException ignored){}
        pm.image("valley");
        pm.image("icons");
        return pm;
    }

    private static String hash(InputStream in)throws Exception{
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        byte[] buffer=new byte[32768];
        for(int n;(n=in.read(buffer))!=-1;)sha.update(buffer,0,n);
        StringBuilder out=new StringBuilder();
        for(byte b:sha.digest())out.append(String.format(Locale.US,"%02x",b&255));
        return out.toString();
    }

    private JSONObject manifest()throws Exception{
        JSONObject root=new JSONObject(new String(Wire.send("/content/v2/manifest","GET","",new JSONObject()),"UTF-8"));
        if(root.optInt("engine")!=12||root.getInt("format")!=2)throw new IOException("Incompatible artwork");
        return root.getJSONObject("files");
    }
    private File file(String digest){return new File(cache,digest+".bin");}

    private static byte[] readBytes(InputStream in,int max)throws IOException{
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        byte[] buffer=new byte[4096];
        for(int n;(n=in.read(buffer))!=-1;){
            if(data.size()+n>max)throw new IOException("Pack too large");
            data.write(buffer,0,n);
        }
        return data.toByteArray();
    }
    private boolean loadRules(File file,boolean install)throws IOException{
        try(InputStream in=new FileInputStream(file)){
            return NativeBridge.configure(readBytes(in,4096),install);
        }
    }
    private boolean valid(String name,File f,String digest,int bytes)throws Exception{
        if(!f.isFile())return false;
        if(name.equals("gameplay")){
            try(InputStream in=new InflaterInputStream(new FileInputStream(f))){
                byte[] src=readBytes(in,65536);
                return NativeBridge.scripts(src,false)&&hash(new ByteArrayInputStream(src)).equals(digest);
            }
        }
        if(name.equals("rules")){
            if(!loadRules(f,false))return false;
            try(InputStream in=new InflaterInputStream(new FileInputStream(f))){return hash(in).equals(digest);}
        }
        if(f.length()!=bytes)return false;
        try(InputStream in=new FileInputStream(f)){if(!hash(in).equals(digest))return false;}
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(f.getPath(),options);
        return "image/webp".equals(options.outMimeType)&&options.outWidth>=32&&options.outHeight>=32
            &&options.outWidth<=4096&&options.outHeight<=4096&&(long)options.outWidth*options.outHeight<=4194304;
    }

    private void download(String name,String digest,int size,Progress progress,int pos)throws Exception{
        File part=File.createTempFile("pack-",".part",cache);
        try{
            byte[] content=Wire.send("/content/v2/pack/"+name+"/"+digest,"GET","",new JSONObject());
            boolean lua=name.equals("rules")||name.equals("gameplay");
            if(content.length>size+8192)throw new IOException("Zlib length");
            try(InputStream raw=new ByteArrayInputStream(content);
                InputStream in=lua?raw:new InflaterInputStream(raw);
                FileOutputStream out=new FileOutputStream(part)){
                out.write(readBytes(in,lua?70000:size));
                out.getFD().sync();
            }
            if(!valid(name,part,digest,size))throw new IOException("Invalid "+name);
            if(!lua){
                Bitmap probe=BitmapFactory.decodeFile(part.getPath());
                if(probe==null)throw new IOException("Unsupported artwork");
                probe.recycle();
            }
            if(!part.renameTo(file(digest)))throw new IOException("Cannot install");
        }finally{part.delete();}
    }

    private void refresh(Progress progress)throws Exception{
        progress.update(8,"بررسی به‌روزرسانی تصویرها");
        JSONObject remote=manifest();
        if(!cache.isDirectory()&&!cache.mkdirs())throw new IOException("Cache");
        Map<String,String> next=new HashMap<>();
        int count=0;
        JSONArray keys=remote.names();
        if(keys==null||keys.length()>128)throw new IOException("Manifest");
        for(int i=0;i<keys.length();i++){
            String name=keys.getString(i);
            if(!name.matches("[a-z][a-z0-9_]{0,39}"))throw new IOException("Pack name");
            if(!remote.has(name))continue;
            JSONObject spec=remote.getJSONObject(name);
            String digest=spec.getString("hash");
            int size=spec.getInt("bytes");
            if(!digest.matches("[0-9a-f]{64}")||size<32||size>8388608)throw new IOException("Bad metadata");
            progress.update(10+i*75/NAMES.length,"بررسی بسته "+(i+1)+" از "+NAMES.length);
            if(Arrays.asList(NAMES).contains(name))try(InputStream local=new InflaterInputStream(atlas(app,name))){
                if(digest.equals(hash(local)))continue;
            }
            if(!valid(name,file(digest),digest,size)){
                progress.update(10+i*75/NAMES.length,"دریافت "+name);
                download(name,digest,size,progress,i);
                count++;
            }
            next.put(name,digest);
        }
        // Activate only after every requested file has passed validation.
        SharedPreferences.Editor edit=index.edit().clear().putString("host",base);
        for(Map.Entry<String,String> e:next.entrySet())edit.putString(e.getKey(),e.getValue());
        if(!edit.commit())throw new IOException("Index write failed");
        active.clear();
        active.putAll(next);
        File[] old=cache.listFiles();
        if(old!=null)for(File f:old){
            String key=f.getName();
            if(key.endsWith(".part")||(key.endsWith(".bin")&&!next.containsValue(key.substring(0,key.length()-4))))f.delete();
        }
        progress.update(88,count==0?"تصاویر آماده‌اند":count+" بسته نصب شد");
    }

    static Bitmap bundled(Context c,String name){
        try(InputStream in=new InflaterInputStream(atlas(c,name))){return BitmapFactory.decodeStream(in);}
        catch(IOException e){throw new IllegalStateException(name,e);}
    }

    Typeface font(){return typeface;}
    Bitmap landscape(){return image("valley");}
    Bitmap image(String name){
        Bitmap b=images.get(name);
        if(b==null){
            if(active.containsKey(name))b=BitmapFactory.decodeFile(file(active.get(name)).getPath());
            if(b==null)b=bundled(app,name);
            images.put(name,b);
        }
        return b;
    }
    private Bitmap cell(String name,int i,int side,boolean flip){
        if(i<0)return null;
        String key=name+":"+i+":"+flip;
        Bitmap b=images.get(key);
        if(b==null){
            Bitmap sheet=image(name);
            int w=sheet.getWidth(),h=sheet.getHeight();
            Matrix matrix=new Matrix();
            if(flip)matrix.setScale(-1,1);
            int top=i/side*h/side,bottom=(i/side+1)*h/side;
            if(name.equals("city")&&h==1254){int[] cuts={0,312,614,933,1254};top=cuts[i/4];bottom=cuts[i/4+1];}
            if(name.equals("heroes")&&h==1254){
                int[] cuts={0,306,601,884,1254};
                top=cuts[i/4];bottom=cuts[i/4+1];
            }
            b=Bitmap.createBitmap(sheet,i%side*w/side,top,w/side,bottom-top,matrix,true);
            images.put(key,b);
        }
        return b;
    }
    Bitmap hud(int row){
        String key="hud"+row;
        if(!images.containsKey(key)){
            Bitmap sheet=image("hud");int h=sheet.getHeight()/4;
            images.put(key,Bitmap.createBitmap(sheet,0,row*h,sheet.getWidth(),h));
        }
        return images.get(key);
    }
    Bitmap effect(int row,int frame){return cell("fx",row*4+Math.min(3,frame),4,false);}
    Bitmap king(int i){
        String key="king"+i;
        if(!images.containsKey(key)){
            Bitmap sheet=image("kings");int w=sheet.getWidth()/3;
            images.put(key,Bitmap.createBitmap(sheet,i*w,0,w,sheet.getHeight()));
        }
        return images.get(key);
    }
    Bitmap panel(int index){return cell("panels",index,2,false);}
    Bitmap ui(String id){return cell("icons",ICONS.indexOf(id),4,false);}
    Bitmap champion(int i,boolean left){return cell("champions",3*i+(int)(android.os.SystemClock.uptimeMillis()/175%3),3,left);}
    Bitmap offerImage(String name){return "festival".equals(name)&&active.containsKey(name)?image(name):invader(3);}
    Bitmap invader(int i){return cell("invaders",i,2,false);}
    Bitmap frameArt(int i){return cell("frames",i,2,false);}
    Bitmap fortress(String id){
        int i=Arrays.asList("townhall","cannon","archertower","wall").indexOf(id);
        return i<0?building(id):cell("forts",i,2,false);
    }
    Bitmap building(String id){
        if("wall".equals(id))return cell("forts",3,2,false);
        if(id.startsWith("flag"))return cell("flags",id.charAt(4)-48,2,false);
        if("hall".equals(id))return invader(2);
        int i=CITY.indexOf(id);
        if(i<0||i==11||i>12)return cell("city",i,4,false);
        return cell(i<4?"town":i<8?"military":"defenses",i==12?3:i%4,2,false);
    }
    Bitmap chest(int i){return cell("loot",i,2,false);}
    Bitmap spell(int row,int frame){return cell("magic",row*4+Math.min(3,frame),4,false);}
    Bitmap unit(String id){return frame(id,false,0);}
    Bitmap unitFrame(String id,char dir){return frame(id,dir=='l',(int)(android.os.SystemClock.uptimeMillis()/150%8));}
    private Bitmap frame(String id,boolean flip,int tick){
        int hero=Arrays.asList("cyrus","shapur","nader").indexOf(id);
        if(hero>=0)return king(hero);
        int i=TROOPS.indexOf(id);
        if(i<0)return null;
        if(i>=8)return cell("mages",(i-8)*8+tick,4,flip);
        return cell(i<4?"army":"heroes",i%4*4+tick%4,4,flip);
    }
}
