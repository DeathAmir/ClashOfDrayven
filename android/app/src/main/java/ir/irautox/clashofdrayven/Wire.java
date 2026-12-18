package ir.irautox.clashofdrayven;
import android.util.Base64;
import org.json.*;
import java.net.*;
import java.io.*;
import java.security.*;
import java.security.spec.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.nio.charset.StandardCharsets;

final class Wire {
    static volatile String pinned;
    static String pair(String expected)throws Exception{
        HttpURLConnection conn=(HttpURLConnection)new URL(NativeBridge.serverBase()+"/public-key").openConnection();
        try{
            conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(5000);conn.setReadTimeout(6000);
            if(conn.getResponseCode()!=200||conn.getContentLength()<380||conn.getContentLength()>640)
                throw new IOException("سرور در دسترس نیست یا قدیمی است • "+conn.getResponseCode());
            byte[] data=new byte[conn.getContentLength()];
            try(DataInputStream input=new DataInputStream(conn.getInputStream())){input.readFully(data);}
            StringBuilder fp=new StringBuilder();
            for(byte b:MessageDigest.getInstance("SHA-256").digest(data))fp.append(String.format(java.util.Locale.US,"%02X",b&255));
            if(!fp.substring(0,20).equalsIgnoreCase(expected))throw new IOException("کد اتصال با کلید سرور یکسان نیست");
            KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(data));
            return Base64.encodeToString(data,Base64.NO_WRAP);
        }finally{conn.disconnect();}
    }
    static byte[] send(String path,String method,String body,JSONObject headers)throws Exception {
        if(pinned==null)throw new IOException("ابتدا کد اتصال سرور را ثبت کن");
        byte[] key=new byte[32];new SecureRandom().nextBytes(key);
        PublicKey pin=KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(Base64.decode(pinned,Base64.DEFAULT)));
        Cipher wrap=Cipher.getInstance("RSA/ECB/OAEPPadding");
        wrap.init(Cipher.ENCRYPT_MODE,pin,new OAEPParameterSpec("SHA-256","MGF1",MGF1ParameterSpec.SHA1,PSource.PSpecified.DEFAULT));
        byte[] start=wrap.doFinal(key);
        SecretKeySpec aes=new SecretKeySpec(key,"AES");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        byte[] nonce=new byte[12],aad="IRX12".getBytes("UTF-8");
        cipher.init(Cipher.ENCRYPT_MODE,aes,new GCMParameterSpec(128,nonce));cipher.updateAAD(aad);
        JSONObject request=new JSONObject().put("path",path).put("method",method).put("body",body)
            .put("headers",headers).put("time",System.currentTimeMillis()/1000);
        byte[] data=cipher.doFinal(request.toString().getBytes(StandardCharsets.UTF_8));
        HttpURLConnection conn=(HttpURLConnection)new URL(NativeBridge.serverBase()+"/wire").openConnection();
        try{
            conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(5000);conn.setReadTimeout(18000);
            conn.setRequestMethod("POST");conn.setDoOutput(true);conn.setFixedLengthStreamingMode(start.length+data.length);
            conn.setRequestProperty("Content-Type","application/octet-stream");
            try(OutputStream out=conn.getOutputStream()){out.write(start);out.write(data);}
            int status=conn.getResponseCode();
            if(status!=200)throw new IOException("ارتباط با سرور برقرار نشد • "+status);
            ByteArrayOutputStream buf=new ByteArrayOutputStream();
            try(InputStream in=conn.getInputStream()){
                byte[] tmp=new byte[8192];
                for(int n;(n=in.read(tmp))!=-1;){if(buf.size()+n>10000000)throw new IOException("response limit");buf.write(tmp,0,n);}
            }
            nonce[11]=1;
            cipher.init(Cipher.DECRYPT_MODE,aes,new GCMParameterSpec(128,nonce));cipher.updateAAD(aad);
            try{return cipher.doFinal(buf.toByteArray());}
            catch(GeneralSecurityException ex){throw new IOException("پاسخ سرور معتبر نیست؛ نسخه و کلید سرور را بررسی کن");}
        }finally{conn.disconnect();}
    }
}
