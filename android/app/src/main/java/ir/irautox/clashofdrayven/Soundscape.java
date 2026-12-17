package ir.irautox.clashofdrayven;
import android.content.Context;
import android.media.*;
import java.util.*;

final class Soundscape {
    private final Context app;
    private final SoundPool pool=new SoundPool.Builder().setMaxStreams(7)
        .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build()).build();
    private final Map<String,Integer> ids=new HashMap<>();
    private final Map<String,Long> last=new HashMap<>();
    private MediaPlayer music;
    private boolean raid,visible,enabled;
    Soundscape(Context context){
        app=context.getApplicationContext();
        enabled=app.getSharedPreferences("audio",0).getBoolean("enabled",true);
        for(String name:"vanguard ranger rogue breaker brute mage healer stormcaller guardian mist cannon death collapse impact reward".split(" ")){
            int res=app.getResources().getIdentifier("s_"+name,"raw",app.getPackageName());
            if(res!=0)ids.put(name,pool.load(app,res,1));
        }
    }
    void hit(String name){
        long now=android.os.SystemClock.uptimeMillis();
        if(!visible||!enabled||!ids.containsKey(name)||now-last.getOrDefault(name,0L)<95)return;
        last.put(name,now);
        pool.play(ids.get(name),.54f,.54f,1,0,.96f+(now%9)*.01f);
    }
    void intro(){
        raid=true;
        music=MediaPlayer.create(app,R.raw.intro);
        if(music!=null)music.setVolume(.48f,.48f);
    }
    void scene(boolean battle){
        if(music!=null&&battle==raid)return;
        if(music!=null)music.release();
        raid=battle;
        music=MediaPlayer.create(app,raid?R.raw.raid:R.raw.oasis);
        if(music!=null){music.setLooping(true);music.setVolume(.25f,.25f);resume(visible);}
    }
    boolean toggle(){
        enabled=!enabled;
        app.getSharedPreferences("audio",0).edit().putBoolean("enabled",enabled).apply();
        resume(visible);
        return enabled;
    }
    void resume(boolean on){
        visible=on;
        if(music!=null){
            if(on&&enabled)music.start();
            else if(music.isPlaying())music.pause();
        }
        if(!on||!enabled)pool.autoPause();
    }
    void close(){if(music!=null)music.release();music=null;pool.release();}
}
