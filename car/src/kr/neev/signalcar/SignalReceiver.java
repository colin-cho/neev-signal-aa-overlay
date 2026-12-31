package kr.neev.signalcar;

import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import kr.neev.link.Radio;
import kr.neev.link.Styles;
import kr.neev.link.Wire;

/**
 * Modified from NEEV 신호등 v0.3.0 (https://github.com/neev-c5g/neev-signal/tree/v0.3.0)
 * Shows signal overlay whenever the head unit screen is on (including Android Auto / viewer screens).
 */
public final class SignalReceiver extends Service implements Radio.Endpoint {
    static SignalReceiver instance;
    String connection="수신 준비 중";
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile int screen=Wire.HIDDEN;
    private Radio radio;
    private String peer="";
    private boolean receiving;
    int selectedStyle=Styles.DEFAULT;
    String connectedAddress(){return receiving?peer:"";}
    private SignalPopup popup;
    private Wire.Frame last=Wire.EMPTY;
    private PowerManager power;
    private long retryWindowAt;

    @Override public void onCreate(){
        super.onCreate();
        popup=new SignalPopup(this);
        power=(PowerManager)getSystemService(POWER_SERVICE);
        instance=this;
    }
    @Override public int onStartCommand(Intent ignored,int flags,int id){
        SharedPreferences p=getSharedPreferences("link",MODE_PRIVATE);
        String next=p.getString("peer","");
        if(!p.getBoolean("active",false) || next.length()==0){
            shutdown();stopSelf();return START_NOT_STICKY;
        }
        if(radio==null || !peer.equals(next)){
            shutdown();
            connection="수신 준비 중";
            peer=next;
            radio=new Radio(peer,true,this);
            radio.start();
        }
        return START_STICKY;
    }
    @Override public IBinder onBind(Intent intent){return null;}
    private boolean onMap(){
        try{
            return power!=null && power.isScreenOn();
        }catch(RuntimeException e){return false;}
    }
    private void hide(int reason){
        popup.hide();screen=reason;
    }
    private final Runnable check=new Runnable(){
        public void run(){
            main.removeCallbacks(this);
            long now=SystemClock.elapsedRealtime();
            if(!last.fresh(now)){
                last=Wire.EMPTY;
                hide(Wire.HIDDEN);
                return;
            }
            if(!onMap())hide(Wire.OFF_MAP);
            else if(now<retryWindowAt)hide(Wire.OVERLAY_ERROR);
            else if(popup.show(last.lights(),last.seconds,last.style))screen=Wire.VISIBLE;
            else {retryWindowAt=now+2000;hide(Wire.OVERLAY_ERROR);}
            // Timeout independently of packet arrival, even if a Bluetooth read blocks.
            main.postDelayed(this,Math.max(1L,Math.min(160L,last.until-SystemClock.elapsedRealtime())));
        }
    };
    @Override public int state(){return screen;}
    @Override public Wire.Frame latest(){return Wire.EMPTY;}
    @Override public void update(final Radio sender,final Wire.Frame f,int ignored,final String message){
        final boolean linked=sender.connected();
        final int style=sender.peerStyle();
        main.post(new Runnable(){
            public void run(){
                if(radio!=sender)return;
                connection=message;
                receiving=linked;
                if(receiving)selectedStyle=style;
                last=f;
                check.run();
            }
        });
    }
    String detail(){
        if(screen==Wire.OVERLAY_ERROR)return "팝업 권한을 확인해 주세요";
        if(last.fresh(SystemClock.elapsedRealtime())){
            return Wire.describe(last.lights())+(last.seconds>0?"  "+last.seconds+"초":"")+"   ·   전체 화면 표시(AA 포함)";
        }
        return "휴대폰 연결됨".equals(connection)?"신호 정보 대기 중":connection;
    }
    private void shutdown(){
        Radio old=radio;radio=null;
        if(old!=null)old.halt();
        main.removeCallbacksAndMessages(null);
        receiving=false;selectedStyle=Styles.DEFAULT;
        last=Wire.EMPTY;hide(Wire.HIDDEN);
    }
    @Override public void onDestroy(){shutdown();instance=null;super.onDestroy();}
}
