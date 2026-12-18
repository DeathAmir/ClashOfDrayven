#include <cmath>
#include <cstdio>
#include <cstring>
#include <cstdlib>
#include <algorithm>
#include <lua.hpp>
#include <zlib.h>
#ifndef DAWN_TEST
#include <jni.h>
#endif

struct Rules {
    float march=1,damage=1,defense=1,heal=36,solar=55,freeze=1.35,cooldown=4,siege=2;
};
static Rules rules;
// The HTTP update channel only accepts numeric Lua tables, never general programs.
static bool parse(const char *data,size_t size,Rules& next){
    if(size<12||size>2048||memcmp(data,"return {",8))return false;
    int depth=0;
    for(size_t i=0;i<size;i++){
        char c=data[i];
        if(!c||!strchr("abcdefghijklmnopqrstuvwxyz0123456789.,= {}\t\n\r",c))return false;
        if(c=='{'&&++depth>1)return false;
    }
    const char* names[]={"march","damage","defense","heal","solar","freeze","cooldown","siege"};
    const float limits[]={2,3,3,200,300,5,12,8};
    float vals[8];
    // Require one assignment per allowed field in canonical order.
    size_t i=8;
    auto skip=[&]{while(i<size&&strchr(" \t\r\n",data[i]))++i;};
    for(auto key:names){
        skip();size_t len=strlen(key);
        if(i+len>=size||memcmp(data+i,key,len))return false;
        i+=len;skip();if(i>=size||data[i++]!='=')return false;
        skip();size_t start=i;
        while(i<size&&strchr("0123456789.",data[i]))++i;
        if(i==start||i-start>12)return false;
        skip();if(i>=size||data[i++]!=',')return false;
    }
    skip();if(i>=size||data[i++]!='}')return false;
    skip();if(i!=size)return false;
    lua_State* L=luaL_newstate();
    if(!L)return false;
    bool ok=luaL_loadbufferx(L,data,size,"balance","t")==0&&lua_pcall(L,0,1,0)==0&&lua_istable(L,-1);
    for(int k=0;k<8&&ok;k++){
        lua_getfield(L,-1,names[k]);
        vals[k]=lua_tonumber(L,-1);
        ok=std::isfinite(vals[k])&&vals[k]>=.1f&&vals[k]<=limits[k];
        lua_pop(L,1);
    }
    lua_close(L);
    if(ok)next={vals[0],vals[1],vals[2],vals[3],vals[4],vals[5],vals[6],vals[7]};
    return ok;
}

// Unit row: x,y,hp,maxHp,speed,range,damage,delay,cooldown,role,skillTimer,pulse,target,hit.
// Target row: x,y,hp,wall,defenseRange,damage,delay,cooldown,shotTarget.
static constexpr int U=14,E=9;
static int nearest(float x,float y,float* rows,int n,int stride,float radius){
    float best=radius*radius;
    int result=-1;
    for(int i=0;i<n;i++){
        float* v=rows+i*stride;
        if(v[2]<=0)continue;
        float dx=v[0]-x,dy=v[1]-y,d=dx*dx+dy*dy;
        if(d<=best){best=d;result=i;}
    }
    return result;
}
static void step(float* units,int n,float* buildings,int m,float dt,int kings){
    for(int i=0;i<n;i++){
        float* f=units+i*U;
        f[12]=-1;f[13]=0;
        if(f[2]<=0)continue;
        int target=nearest(f[0],f[1],buildings,m,E,2);
        if(target<0)continue;
        f[12]=target;
        float* b=buildings+E*target;
        float dx=b[0]-f[0],dy=b[1]-f[1],distance=hypotf(dx,dy);
        f[8]=std::max(0.f,f[8]-dt);
        f[10]-=dt;f[11]=std::max(0.f,f[11]-dt);
        int role=int(f[9]);
        if(role>=1&&role<=3&&f[10]<=0&&(role==1||distance<.21f)){
            f[10]=role==1?2.4f:rules.cooldown;
            f[11]=.55f;
            for(int j=0;j<(role==1?n:m);j++){
                float* v=role==1?units+j*U:buildings+j*E;
                if(v[2]<=0||hypotf(v[0]-f[0],v[1]-f[1])>(role==1?.16f:.21f))continue;
                if(role==1)v[2]=std::min(v[3],v[2]+rules.heal);
                if(role==2)v[7]=std::max(v[7],rules.freeze);
                if(role==3)v[2]=std::max(1.f,v[2]-rules.solar);
            }
        }
        // Avoid a zero-length last step at the range boundary.
        if(distance>f[5]+.00001f){
            float delta=std::min(f[4]*rules.march*dt*(kings&4?1.12f:1.f),distance-f[5]);
            f[0]+=dx*delta/distance;f[1]+=dy*delta/distance;
        }else if(f[8]<=0){
            float hit=f[6]*rules.damage*(kings&1?1.1f:1.f);
            if(role==4&&b[3]>0)hit*=rules.siege;
            f[8]=f[7]; f[13]=hit;
            if(f[5]<=.08f)b[2]=std::max(0.f,b[2]-hit);
        }
    }
    for(int i=0;i<m;i++){
        float* b=buildings+i*E;
        b[8]=-1;
        if(b[2]<=0||b[4]<=0)continue;
        b[7]-=dt;
        if(b[7]>0)continue;
        b[8]=nearest(b[0],b[1],units,n,U,b[4]);
        if(b[8]>=0){b[7]=b[6];b[5]*=rules.defense*(kings&2?.88f:1.f);}
    }
}
static lua_State* state=nullptr;
static void budget(lua_State* L,lua_Debug*){luaL_error(L,"instruction limit");}
static bool evaluate(int op,const char* id,const int* args,double* values){

    if(!state){
        const unsigned char code[]={
#include "gameplay.inc"
        };
        unsigned char text[65536];
        uLongf len=sizeof(text);
        if(uncompress(text,&len,code,sizeof(code))!=Z_OK)return false;
        lua_State* fresh=luaL_newstate();
        if(!fresh)return false;
        if(luaL_loadbufferx(fresh,(char*)text,len,"gameplay","t")||lua_pcall(fresh,0,1,0)||!lua_isfunction(fresh,1)){
            lua_close(fresh);return false;
        }
        state=fresh;
    }
    lua_pushvalue(state,1);
    lua_pushinteger(state,op);
    lua_pushstring(state,id);
    for(int i=0;i<4;i++)lua_pushinteger(state,args[i]);
    if(lua_pcall(state,6,4,0)){lua_settop(state,1);return false;}
    for(int i=0;i<4;i++)values[i]=lua_tonumber(state,2+i);
    lua_settop(state,1);
    return true;
}
#ifndef DAWN_TEST
#define JNI(name) Java_ir_irautox_clashofdrayven_NativeBridge_##name
extern "C" JNIEXPORT jstring JNICALL JNI(serverBase)(JNIEnv* env,jclass){
    static volatile const unsigned char data[]={197,166,131,108,123,73,164,217,167,155,106,48,6,246,157,177,143,24,127,88,164,128};
    char plain[sizeof(data)+1]={};
    for(size_t i=0;i<sizeof(data);i++)plain[i]=data[i]^((173+i*37)&255);
    return env->NewStringUTF(plain);
}
extern "C" JNIEXPORT jstring JNICALL JNI(fingerprint)(JNIEnv* env,jclass){
    static volatile const unsigned char data[]={154,225,193,94,114,82,207,135,230,188,92,115,42,205,242,238,200,100,113,40};
    char plain[sizeof(data)+1]={};
    for(size_t i=0;i<sizeof(data);i++)plain[i]=data[i]^((173+i*37)&255);
    return env->NewStringUTF(plain);
}
extern "C" JNIEXPORT jboolean JNICALL JNI(scripts)(JNIEnv* e,jclass,jbyteArray source,jboolean commit){
    int n=e->GetArrayLength(source);
    if(n<30||n>65536)return false;
    lua_State* fresh=luaL_newstate();
    if(!fresh)return false;
    lua_sethook(fresh,budget,LUA_MASKCOUNT,50000);
    jbyte* bytes=e->GetByteArrayElements(source,nullptr);
    if(!bytes){lua_close(fresh);return false;}
    int failed=luaL_loadbufferx(fresh,(char*)bytes,n,"rules","t");
    e->ReleaseByteArrayElements(source,bytes,JNI_ABORT);
    if(failed||lua_pcall(fresh,0,1,0)||!lua_isfunction(fresh,1)){lua_close(fresh);return false;}
    if(commit){if(state)lua_close(state);state=fresh;}else lua_close(fresh);
    return true;
}
// The Java bridge serializes all access to the gameplay VM.
extern "C" JNIEXPORT jdoubleArray JNICALL JNI(callLua)(JNIEnv* env,jclass,jint op,jstring id,jint a,jint b,jint c,jint d){
    const char* key=env->GetStringUTFChars(id,nullptr);
    if(!key)return nullptr;
    int args[]={a,b,c,d};double out[4]={};
    bool ok=evaluate(op,key,args,out);
    env->ReleaseStringUTFChars(id,key);
    if(!ok){env->ThrowNew(env->FindClass("java/lang/IllegalStateException"),"Lua game rule failed");return nullptr;}
    auto result=env->NewDoubleArray(4);
    if(result)env->SetDoubleArrayRegion(result,0,4,out);
    return result;
}
extern "C" JNIEXPORT jboolean JNICALL JNI(configure)(JNIEnv* env,jclass,jbyteArray bytes,jboolean commit){
    int len=env->GetArrayLength(bytes);
    if(len>4096)return false;
    unsigned char compressed[4096],plain[2048];
    env->GetByteArrayRegion(bytes,0,len,(jbyte*)compressed);
    uLongf n=sizeof(plain);
    if(uncompress(plain,&n,compressed,len)!=Z_OK)return false;
    Rules temp;
    if(!parse((char*)plain,n,temp))return false;
    if(commit)rules=temp;
    return true;
}
extern "C" JNIEXPORT void JNICALL JNI(simulate)(JNIEnv* env,jclass,jfloatArray units,jint n,jfloatArray enemies,jint m,jfloat dt,jint kings){
    if(n<=0||m<=0||n>env->GetArrayLength(units)/U||m>env->GetArrayLength(enemies)/E)return;
    auto u=env->GetFloatArrayElements(units,nullptr);
    auto e=env->GetFloatArrayElements(enemies,nullptr);
    if(u&&e)step(u,n,e,m,dt,kings);
    if(u)env->ReleaseFloatArrayElements(units,u,0);
    if(e)env->ReleaseFloatArrayElements(enemies,e,0);
}
#else
#include <cassert>
int main(){
    int args[]={1,100,3,0};double values[4];
    assert(evaluate(1,"guardian",args,values)&&values[2]==150);
    assert(evaluate(8,"",args,values)&&values[0]==1870&&values[1]==1560);
    assert(evaluate(4,"elixir",args,values)&&values[0]==1);
    char src[2048];size_t n=fread(src,1,sizeof(src),stdin);
    assert(parse(src,n,rules));assert(!parse("return {os.execute()}",21,rules));
    float fighter[U]={.1f,.4f,120,120,.135f,.052f,20,.7f};
    float base[E]={.8f,.4f,100,0,.2f,14,.7f};
    for(int i=0;i<800;i++)step(fighter,1,base,1,.016f,0);
    assert(base[2]==0);
    fighter[0]=.8f-.05200003f;fighter[8]=0;base[2]=50;
    step(fighter,1,base,1,.016f,0);assert(base[2]==30);
    assert(evaluate(9,"mage",args,values)&&values[1]>.3&&values[2]>0);
    fighter[5]=.122f;fighter[8]=0;step(fighter,1,base,1,.016f,0);
    assert(base[2]==30&&fighter[13]==20);
    puts("Lua configuration, travel and boundary attack passed");
}
#endif
