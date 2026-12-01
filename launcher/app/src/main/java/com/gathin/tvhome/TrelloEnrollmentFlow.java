package com.gathin.tvhome;

import android.net.Uri;

/** Phone-first setup. Only authenticated ciphertext reaches the temporary LAN receiver. */
final class TrelloEnrollmentFlow {
    // This page must be hosted and registered as an allowed origin before release.
    private static final String PAGE="https://biohack.net/homeboard/trello-connect/", ORIGIN="https://biohack.net";
    private final MainActivity activity;
    private final TrelloRepository repository;
    private TrelloEnrollmentServer server;
    private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable timeout=this::expire;
    private int generation;
    private long panelIdentity;
    private boolean received, saving, finished;
    TrelloEnrollmentFlow(MainActivity activity,TrelloRepository repository){this.activity=activity;this.repository=repository;}
    void start(){
        stop();received=false;saving=false;finished=false;final int attempt=++generation;String address=PhoneEditor.address(activity);
        if(address==null){activity.phoneMessage(R.string.hb_phone_no_network);activity.trelloSetupFinished();return;}
        TrelloEnrollmentSession session=new TrelloEnrollmentSession();
        try{
            for(int port=8777;port<8789;port++){
                TrelloEnrollmentServer candidate=new TrelloEnrollmentServer(address,port,ORIGIN,session,credentials->activity.runOnUiThread(()->receive(attempt,credentials)));
                try{candidate.start(5000,false);server=candidate;
                    String device="http://"+address+":"+port+"/enroll";
                    String fragment="session="+Uri.encode(session.id())+"&secret="+Uri.encode(session.qrSecret())+"&device="+Uri.encode(device);
                    String url=PAGE+"#"+fragment;handler.postDelayed(timeout,5*60*1000L);
                    panel(activity.getString(R.string.hb_trello_setup),activity.getString(R.string.hb_trello_scan_setup),PhoneEditor.qr(url),new String[]{activity.getString(R.string.hb_fs_back)},i->activity.phoneDismiss());
                    return;
                }catch(java.io.IOException unavailable){candidate.stop();session=new TrelloEnrollmentSession();}
            }
            throw new java.io.IOException("No available port");
        }catch(Exception failure){stop();activity.phoneMessage(R.string.hb_phone_unavailable);activity.trelloSetupFinished();}
    }
    private void receive(int attempt,TrelloCredentialStore.Credentials candidate){
        if(attempt!=generation||!panelVisible())return;
        received=true;
        panel(activity.getString(R.string.hb_trello_title),activity.getString(R.string.hb_trello_checking),null,
                new String[]{activity.getString(R.string.hb_fs_back)},i->activity.phoneDismiss());
        repository.probe(candidate,board->{
            if(attempt!=generation||!panelVisible())return;
            if(board==null){failure();return;}
            panel(activity.getString(R.string.hb_trello_title),board.name+"\n\n"+activity.getString(R.string.hb_trello_confirm),null,
                    new String[]{activity.getString(R.string.hb_trello_connect),activity.getString(R.string.hb_fs_back)},choice->{
                        if(choice!=0){activity.phoneDismiss();return;}
                        saving=true;
                        panel(activity.getString(R.string.hb_trello_title),activity.getString(R.string.hb_trello_connecting),null,
                                new String[]{activity.getString(R.string.hb_close)},i->activity.phoneDismiss());
                        repository.connect(candidate,ok->{
                            if(attempt!=generation)return;
                            saving=false;finish(ok?TrelloEnrollmentStatus.State.CONNECTED:TrelloEnrollmentStatus.State.FAILED);
                            if(!panelVisible())return;
                            if(ok)activity.phoneDismiss();else failure();
                        });
                    });
        });
    }
    private void expire(){if(server!=null){boolean show=!finished&&!saving&&panelVisible();stop();if(show)panel(activity.getString(R.string.hb_trello_title),activity.getString(R.string.hb_trello_expired),null,new String[]{activity.getString(R.string.hb_fs_back)},i->activity.phoneDismiss());}}
    private void failure(){finish(TrelloEnrollmentStatus.State.FAILED);panel(activity.getString(R.string.hb_trello_title),activity.getString(R.string.hb_trello_failed),null,
            new String[]{activity.getString(R.string.hb_fs_back)},i->activity.phoneDismiss());}
    private boolean panelVisible(){return activity.phoneForeground()&&activity.trelloPairingVisible()&&panelIdentity==activity.phonePanelIdentity();}
    private void panel(String title,String message,android.graphics.Bitmap bitmap,String[] choices,java.util.function.IntConsumer action){activity.phonePanel(title,message,bitmap,choices,action);panelIdentity=activity.phonePanelIdentity();}
    private void closeServer(){handler.removeCallbacks(timeout);if(server!=null){server.stop();server=null;}}
    private void finish(TrelloEnrollmentStatus.State state){if(finished)return;finished=true;if(server!=null)server.finish(state);handler.removeCallbacks(timeout);handler.postDelayed(timeout,60000);}
    void dismiss(){
        if(saving||finished)return;
        if(received){generation++;finish(TrelloEnrollmentStatus.State.CANCELLED);}else stop();
    }
    void stop(){generation++;closeServer();}
}
