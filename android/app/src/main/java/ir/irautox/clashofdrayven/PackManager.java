package ir.irautox.clashofdrayven;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.util.Log;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

final class PackManager {
    interface Progress { void update(int percent,String stage); }
    private static final String[] NAMES={"loading","title","panels","icons","city","valley","army","heroes","mages"};
    private static final List<String> ICONS=Arrays.asList("attack","shop","army","clan","profile","builder","chat","star","gold","elixir","gem","settings","eagle","scroll","fire","shield");
    private static final List<String> CITY=Arrays.asList("townhall","goldmine","elixircollector","goldstorage","elixirstorage","barracks","armycamp","cannon","archertower","mortar","airdefense","wall","clancastle","pine","rocks","fountain");
    private static final List<String> TROOPS=Arrays.asList("vanguard","ranger","rogue","breaker","brute","mage","guardian","mist","healer","stormcaller");
    private final Map<String,Bitmap> images=new HashMap<>();
    private final Map<String,String> active=new HashMap<>();
    private final Context app;
    private final File cache;
    private final SharedPreferences index;
    private final Typeface typeface;
    private final String base=NativeBridge.serverBase();

    private PackManager(Context context){
        app=context.getApplicationContext();
        typeface=Typeface.createFromAsset(app.getAssets(),"fonts/vazir.ttf");
        cache=new File(app.getFilesDir(),"dawn-v1");
        index=app.getSharedPreferences("dawn-v1",0);
        if(base.equals(index.getString("host",""))){
            for(String name:NAMES){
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

    private HttpURLConnection connect(String path)throws IOException{
        HttpURLConnection conn=(HttpURLConnection)new URL(base+"/content/v1/"+path).openConnection();
        conn.setInstanceFollowRedirects(false);
        conn.setUseCaches(false);
        conn.setConnectTimeout(3500);
        conn.setReadTimeout(12000);
        if(conn.getResponseCode()!=200){conn.disconnect();throw new IOException("Pack unavailable");}
        return conn;
    }

    private JSONObject manifest()throws Exception{
        HttpURLConnection conn=connect("manifest");
        try(InputStream in=conn.getInputStream();ByteArrayOutputStream data=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];
            for(int n;(n=in.read(buf))!=-1;){
                if(data.size()+n>16384)throw new IOException("Manifest too large");
                data.write(buf,0,n);
            }
            JSONObject root=new JSONObject(data.toString("UTF-8"));
            if(root.getInt("format")!=1)throw new IOException("Incompatible artwork");
            return root.getJSONObject("files");
        }finally{conn.disconnect();}
    }

    private File file(String digest){return new File(cache,digest+".png");}

    private boolean valid(File f,String digest,int bytes)throws Exception{
        if(!f.isFile()||f.length()!=bytes)return false;
        try(InputStream in=new FileInputStream(f)){if(!hash(in).equals(digest))return false;}
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(f.getPath(),options);
        return "image/png".equals(options.outMimeType)&&options.outWidth>=32&&options.outHeight>=32
            &&options.outWidth<=4096&&options.outHeight<=4096&&(long)options.outWidth*options.outHeight<=4194304;
    }

    private void download(String name,String digest,int size,Progress progress,int pos)throws Exception{
        File part=File.createTempFile("pack-",".part",cache);
        HttpURLConnection conn=null;
        try{
            conn=connect("pack/"+name+"/"+digest);
            if(conn.getContentLength()<0||conn.getContentLength()>size+1024)throw new IOException("ZIP length");
            try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(conn.getInputStream()));
                FileOutputStream out=new FileOutputStream(part)){
                ZipEntry entry=zip.getNextEntry();
                if(entry==null||!entry.getName().equals(name+".png")||entry.getMethod()!=ZipEntry.STORED||entry.getSize()!=size)
                    throw new IOException("Unexpected pack");
                byte[] buf=new byte[32768];
                int total=0,last=-1;
                for(int n;(n=zip.read(buf))!=-1;){
                    total+=n;
                    if(total>size)throw new IOException("Overflow");
                    out.write(buf,0,n);
                    int percent=100*total/size;
                    if(percent!=last){
                        progress.update(10+pos*8+percent*8/100,"دریافت "+name+"  "+percent+"٪");
                        last=percent;
                    }
                }
                if(total!=size||zip.getNextEntry()!=null)throw new IOException("Invalid pack");
                out.getFD().sync();
            }
            if(!valid(part,digest,size))throw new IOException("Corrupt PNG");
            Bitmap probe=BitmapFactory.decodeFile(part.getPath());
            if(probe==null)throw new IOException("Unsupported artwork");
            probe.recycle();
            if(!part.renameTo(file(digest)))throw new IOException("Cannot install");
        }finally{if(conn!=null)conn.disconnect();part.delete();}
    }

    private void refresh(Progress progress)throws Exception{
        progress.update(8,"بررسی به‌روزرسانی تصویرها");
        JSONObject remote=manifest();
        if(!cache.isDirectory()&&!cache.mkdirs())throw new IOException("Cache");
        Map<String,String> next=new HashMap<>();
        int count=0;
        for(int i=0;i<NAMES.length;i++){
            String name=NAMES[i];
            if(!remote.has(name))continue;
            JSONObject spec=remote.getJSONObject(name);
            String digest=spec.getString("hash");
            int size=spec.getInt("bytes");
            if(!digest.matches("[0-9a-f]{64}")||size<32||size>8388608)throw new IOException("Bad metadata");
            try(InputStream local=app.getAssets().open("dawn/"+name+".png")){
                if(digest.equals(hash(local)))continue;
            }
            if(!valid(file(digest),digest,size)){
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
            if(key.endsWith(".part")||(key.endsWith(".png")&&!next.containsValue(key.substring(0,key.length()-4))))f.delete();
        }
        progress.update(88,count==0?"تصاویر آماده‌اند":count+" بسته نصب شد");
    }

    static Bitmap bundled(Context c,String name){
        try(InputStream in=c.getAssets().open("dawn/"+name+".png")){return BitmapFactory.decodeStream(in);}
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
    Bitmap panel(int index){return cell("panels",index,2,false);}
    Bitmap ui(String id){return cell("icons",ICONS.indexOf(id),4,false);}
    Bitmap building(String id){return cell("city",CITY.indexOf(id),4,false);}
    Bitmap unit(String id){return frame(id,false,0);}
    Bitmap unitFrame(String id,char dir){return frame(id,dir=='l',(int)(android.os.SystemClock.uptimeMillis()/150%8));}
    private Bitmap frame(String id,boolean flip,int tick){
        int i=TROOPS.indexOf(id);
        if(i<0)return null;
        if(i>=8)return cell("mages",(i-8)*8+tick,4,flip);
        return cell(i<4?"army":"heroes",i%4*4+tick%4,4,flip);
    }
}
